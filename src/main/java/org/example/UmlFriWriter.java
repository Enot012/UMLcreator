package org.example;

import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public class UmlFriWriter implements ModelListener {
    /**
     * Формат имён/типов, приходящих от ProjectWalker/JavaParser (ModelListener):
     * - startPackage(name): имя пакета из CompilationUnit, например "org.example" или "".
     * - startType(...): kind = "class"|"interface"|"enum"; name = простое имя; qualifiedName = FQN или простое;
     *   extendsTypes/implementsTypes/annotations = строковые представления JavaParser (toString/asString),
     *   например "Base<T>", "Runnable", "Override"; modifiers = ключевые слова типа, например ["public","abstract"].
     * - field(name, type, modifiers): type = JavaParser getTypeAsString(), например "String", "List<Param>",
     *   "Map<String, Object>"; modifiers = ключевые слова JavaParser, например ["private","static","final"].
     * - method(name, returnType, params, modifiers): name = getNameAsString(); returnType = getTypeAsString(),
     *   например "void", "List<String>"; params = Param(name,type), type как getTypeAsString();
     *   modifiers = ["public","static"...].
     * - События идут в порядке обхода AST: package -> type -> field/method/вложенный type -> endType -> endPackage.
     *
     * Схема вывода соответствует реальному формату umlfri2 (см. datalayer/savers/projectsaver.py и
     * addons/infjavauml/metamodel в репозитории umlfri2): extends/implements моделируются как настоящие
     * Connection (generalisation/implementation) между Element'ами типа "class", а не как текст; Java-пакеты
     * моделируются как настоящие вложенные Element type="package".
     */

    private static final String MODEL_NS = "http://umlfri.org/v2/model.xsd";
    private static final String METAMODEL_ID = "urn:umlfri.org:metamodel:infjavauml";
    private static final String METAMODEL_VERSION = "0.2.0";

    // Грубая оценка размера блока по содержимому (umlfri2 сам доращивает блок до содержимого,
    // если сохранённый width/height меньше необходимого — см. ElementVisual.__create_appearance_object
    // в репозитории umlfri2 — поэтому вместо фиксированного размера на ячейку сетки оцениваем
    // размер каждого блока по его тексту, с запасом, чтобы не оказаться меньше реального).
    private static final double CHAR_PX = 7.4;
    private static final int LINE_H = 18;
    private static final int SECTION_PAD = 10;
    private static final int DIVIDER_H = 4;
    private static final int MIN_W = 160;
    private static final int MIN_H = 70;
    private static final int SAFETY = 10;

    private final Path outFile;
    private final String projectName;
    private final List<TypeInfo> types = new ArrayList<>();
    private final Map<String, TypeInfo> byQualifiedName = new LinkedHashMap<>();
    private final Map<String, List<TypeInfo>> bySimpleName = new LinkedHashMap<>();
    private final Deque<TypeInfo> stack = new ArrayDeque<>();
    private String currentPackage = "";
    private int variant = 0;
    private CompactLayout.Anchor anchor = CompactLayout.Anchor.MIDDLE;

    /**
     * Настройка раскладки: {@code variant} — номер варианта (0 = лучший, больше = сильнее отличается),
     * {@code anchor} — точка холста, к которой притягиваются блоки.
     */
    public UmlFriWriter layoutOptions(int variant, CompactLayout.Anchor anchor) {
        this.variant = Math.max(0, variant);
        this.anchor = anchor == null ? CompactLayout.Anchor.MIDDLE : anchor;
        return this;
    }

    public UmlFriWriter(Path outFile) {
        this(outFile, defaultProjectName(outFile));
    }

    public UmlFriWriter(Path outFile, String projectName) {
        this.outFile = outFile;
        this.projectName = projectName;
    }

    private static String defaultProjectName(Path outFile) {
        String name = outFile.getFileName().toString();
        if (name.toLowerCase().endsWith(".frip2")) {
            name = name.substring(0, name.length() - 6);
        }
        return name.isEmpty() ? "Project" : name;
    }

    @Override
    public void startPackage(String name) {
        currentPackage = name == null ? "" : name;
    }

    @Override
    public void startType(String kind, String name, String qualifiedName,
                          List<String> extendsTypes, List<String> implementsTypes,
                          List<String> annotations, List<String> modifiers) {
        String qn = qualifiedName == null || qualifiedName.isBlank() ? name : qualifiedName;
        TypeInfo parent = stack.peekLast();
        TypeInfo info = new TypeInfo(uuid(), kind, name, qn, currentPackage, parent,
                extendsTypes, implementsTypes, annotations, modifiers);
        types.add(info);
        byQualifiedName.put(qn, info);
        bySimpleName.computeIfAbsent(name, k -> new ArrayList<>()).add(info);
        stack.addLast(info);
    }

    @Override
    public void field(String name, String type, List<String> modifiers) {
        TypeInfo current = stack.peekLast();
        if (current != null) {
            current.fields.add(new FieldInfo(name, type, modifiers));
        }
    }

    @Override
    public void method(String name, String returnType, List<Param> params, List<String> modifiers) {
        TypeInfo current = stack.peekLast();
        if (current != null) {
            current.methods.add(new MethodInfo(name, returnType, params, modifiers));
        }
    }

    @Override
    public void references(List<String> names) {
        TypeInfo current = stack.peekLast();
        if (current != null && names != null) {
            current.references.addAll(names);
        }
    }

    @Override
    public void endType() {
        if (!stack.isEmpty()) {
            stack.removeLast();
        }
    }

    @Override
    public void endPackage() {
        currentPackage = "";
    }

    @Override
    public void finish() {
        try {
            write();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    public void write() throws IOException {
        Path parent = outFile.toAbsolutePath().getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }

        List<ConnectionInfo> connections = resolveConnections();
        layout(connections);
        routeConnections(connections);
        PackageNode packageTree = buildPackageTree();

        String projectId = uuid();
        String diagramId = uuid();
        String pkgId = uuid();

        String projectXml = buildProjectXml(projectId, diagramId, pkgId, packageTree, connections);
        String solutionXml = buildSolutionXml(uuid(), projectId);

        try (OutputStream fos = Files.newOutputStream(outFile);
             BufferedOutputStream bos = new BufferedOutputStream(fos);
             ZipOutputStream zos = new ZipOutputStream(bos)) {
            writeStoredEntry(zos, "mimetype", "application/vnd.umlfri2.solution".getBytes(StandardCharsets.UTF_8));
            writeDeflatedEntry(zos, "version", "2.0.1".getBytes(StandardCharsets.UTF_8));
            writeDeflatedEntry(zos, "solution.xml", solutionXml.getBytes(StandardCharsets.UTF_8));
            writeDeflatedEntry(zos, "project/" + projectId + ".xml", projectXml.getBytes(StandardCharsets.UTF_8));
        }
    }

    /**
     * Компактная силовая раскладка (см. {@link CompactLayout}). Притяжение: наследование/реализация — сильное,
     * ассоциации — среднее, упоминания имён проекта в телах и сигнатурах — слабое (чтобы связанные классы
     * оказывались рядом, даже если линия между ними не рисуется). Размеры округляются до кратных 20.
     */
    private void layout(List<ConnectionInfo> connections) {
        int n = types.size();
        int[] w = new int[n];
        int[] h = new int[n];
        for (int i = 0; i < n; i++) {
            TypeInfo t = types.get(i);
            t.idx = i;
            int[] size = computeSize(t);
            t.w = (size[0] + 19) / 20 * 20;
            t.h = (size[1] + 19) / 20 * 20;
            w[i] = t.w;
            h[i] = t.h;
        }

        Map<Long, Integer> weights = new LinkedHashMap<>();
        for (ConnectionInfo c : connections) {
            int weight = c.isHierarchy() ? 30 : c.isComposition() ? 40 : 12;
            addWeight(weights, c.source.idx, c.destination.idx, weight, n, false);
        }
        for (TypeInfo t : types) {
            List<String> names = new ArrayList<>(t.references);
            for (FieldInfo f : t.fields) names.addAll(identifiers(f.type));
            for (MethodInfo m : t.methods) {
                names.addAll(identifiers(m.returnType));
                if (m.params != null) for (Param p : m.params) names.addAll(identifiers(p.type()));
            }
            Map<TypeInfo, Integer> mentions = new LinkedHashMap<>();
            for (String name : names) {
                List<TypeInfo> cands = bySimpleName.get(name);
                if (cands == null || cands.size() != 1 || cands.get(0) == t) continue;
                mentions.merge(cands.get(0), 1, Integer::sum);
            }
            mentions.forEach((target, cnt) -> addWeight(weights, t.idx, target.idx, Math.min(cnt, 6), n, true));
        }
        List<int[]> edges = new ArrayList<>();
        weights.forEach((k, v) -> edges.add(new int[]{(int) (k / n), (int) (k % n), Math.min(v, 40)}));

        List<int[]> drawn = new ArrayList<>();
        for (ConnectionInfo c : connections) drawn.add(new int[]{c.source.idx, c.destination.idx});

        CompactLayout.Result r = CompactLayout.layout(w, h, edges, drawn, variant, anchor);
        for (TypeInfo t : types) {
            t.x = r.x[t.idx];
            t.y = r.y[t.idx];
        }
    }

    private static void addWeight(Map<Long, Integer> weights, int a, int b, int weight, int n, boolean weak) {
        if (a == b) return;
        long key = (long) Math.min(a, b) * n + Math.max(a, b);
        weights.merge(key, weight, Integer::sum);
    }

    private static List<String> identifiers(String type) {
        List<String> r = new ArrayList<>();
        if (type == null) return r;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("[A-Za-z_][A-Za-z0-9_]*").matcher(type);
        while (m.find()) r.add(m.group());
        return r;
    }

    /**
     * Приблизительный размер блока по его содержимому (имя/стереотип/поля/методы), с запасом.
     * umlfri2 измеряет текст настоящими метриками шрифта и доращивает блок, если наш сохранённый
     * размер окажется меньше — здесь достаточно не промахнуться мимо, а не совпасть пиксель-в-пиксель.
     */
    private int[] computeSize(TypeInfo t) {
        List<String> lines = new ArrayList<>();
        lines.add(t.name);
        String stereotype = stereotypeFor(t);
        if (!stereotype.isEmpty()) {
            lines.add("«" + stereotype + "»");
        }
        for (FieldInfo f : t.fields) {
            String vis = visibility(f.modifiers);
            String type = (f.type != null && !f.type.isBlank()) ? ": " + f.type : "";
            String fst = hasModifier(f.modifiers, "final") ? "«final»  " : "";
            lines.add((vis == null ? "" : vis + " ") + fst + f.name + type);
        }
        for (MethodInfo m : t.methods) {
            String vis = visibility(m.modifiers);
            String params = m.params == null ? "" : m.params.stream()
                    .map(p -> p.name() + (p.type() != null && !p.type().isBlank() ? ": " + p.type() : ""))
                    .reduce((a, b) -> a + ", " + b).orElse("");
            String rtype = (m.returnType != null && !m.returnType.isBlank()) ? ": " + m.returnType : "";
            String mst = hasModifier(m.modifiers, "final") ? "«final»  " : "";
            lines.add((vis == null ? "" : vis + " ") + mst + m.name + "(" + params + ")" + rtype);
        }

        int maxLen = lines.stream().mapToInt(String::length).max().orElse(10);
        int width = Math.max(MIN_W, (int) Math.ceil(maxLen * CHAR_PX) + SAFETY * 2);

        int height = LINE_H + SECTION_PAD;
        if (!stereotype.isEmpty()) height += LINE_H;
        if (!t.fields.isEmpty()) height += DIVIDER_H + SECTION_PAD + t.fields.size() * LINE_H;
        if (!t.methods.isEmpty()) height += DIVIDER_H + SECTION_PAD + t.methods.size() * LINE_H;
        height = Math.max(MIN_H, height + SAFETY);

        return new int[]{width, height};
    }

    /**
     * Превращает extends/implements в настоящие связи umlfri2 (generalisation/implementation) там,
     * где цель однозначно находится среди разобранных типов. Нераспознанные ссылки (внешние классы
     * вроде {@code Thread} или неоднозначные простые имена) остаются текстом в note типа.
     */
    private List<ConnectionInfo> resolveConnections() {
        List<ConnectionInfo> result = new ArrayList<>();
        Map<String, TypeInfo> external = new LinkedHashMap<>();
        for (TypeInfo t : List.copyOf(types)) {
            for (String ext : t.extendsTypes) {
                TypeInfo target = resolve(ext);
                if (target == null) target = externalType(ext, "class", external);
                if (target != null && target != t) {
                    addRelation(result, t, target, "generalisation", ext);
                }
            }
            for (String impl : t.implementsTypes) {
                TypeInfo target = resolve(impl);
                if (target == null) target = externalType(impl, "interface", external);
                if (target != null && target != t) {
                    addRelation(result, t, target, "implementation", impl);
                }
            }
        }
        types.addAll(external.values());
        addNestedCompositions(result);
        addAssociations(result);
        return result;
    }

    /**
     * Композиция для вложенных (внутренних) классов: связь идёт от вложенного типа к охватывающему,
     * ромб рисуется у внешнего класса (метамодель ставит стрелку на конец назначения).
     */
    private void addNestedCompositions(List<ConnectionInfo> result) {
        for (TypeInfo t : List.copyOf(types)) {
            if (t.parent == null || t.external) continue;
            addRelation(result, t, t.parent, "composition", t.parent.name);
        }
    }

    private void addRelation(List<ConnectionInfo> result, TypeInfo from, TypeInfo to, String type, String ref) {
        ConnectionInfo c = new ConnectionInfo(uuid(), type, from, to);
        from.outgoingConnections.add(c);
        from.resolvedRelations.add(ref);
        result.add(c);
    }

    /**
     * Блок для типа из библиотек (например, {@code JPanel}, {@code Runnable}), на который ссылается extends/implements.
     * Не создаётся, если простое имя совпадает с классом проекта (неоднозначная ссылка остаётся текстом в note).
     * Блок один на имя; в таблицы поиска по именам не добавляется, поэтому ассоциации к нему не строятся.
     */
    private TypeInfo externalType(String typeRef, String kind, Map<String, TypeInfo> external) {
        if (typeRef == null || typeRef.isBlank()) return null;
        String bare = (typeRef.contains("<") ? typeRef.substring(0, typeRef.indexOf('<')) : typeRef).trim();
        String simple = simpleNameOf(bare);
        if (simple.isEmpty() || bySimpleName.containsKey(simple)) return null;
        TypeInfo existing = external.get(simple);
        if (existing != null) return existing;
        TypeInfo t = new TypeInfo(uuid(), kind, simple, bare, "", null,
                List.of(), List.of(), List.of(), List.of());
        t.external = true;
        external.put(simple, t);
        return t;
    }

    /**
     * Добавляет ассоциации "класс -> класс проекта" только для полей: класс владеет полем типа другого
     * класса (в том числе {@code List<X>} и массивы — тогда на конце кратность "*"). Типы только в параметрах
     * и возвращаемых значениях методов связей не создают. Одна связь на пару; если связь есть в обе стороны,
     * она объединяется в одну двустороннюю. Пары, уже связанные наследованием, пропускаются.
     */
    private void addAssociations(List<ConnectionInfo> result) {
        Map<String, ConnectionInfo> byPair = new LinkedHashMap<>();
        for (TypeInfo t : types) {
            if (t.external) continue;
            Map<TypeInfo, Boolean> many = new LinkedHashMap<>();
            for (FieldInfo f : t.fields) {
                for (TypeInfo target : referencedTypes(f.type)) {
                    if (target == t) continue;
                    many.merge(target, isMany(f.type), (a, b) -> a || b);
                }
            }
            for (Map.Entry<TypeInfo, Boolean> en : many.entrySet()) {
                TypeInfo target = en.getKey();
                if (isRelated(result, t, target)) continue;
                ConnectionInfo reverse = byPair.get(target.id + ">" + t.id);
                if (reverse != null) {
                    reverse.direction = "bidirectional";
                    continue;
                }
                ConnectionInfo c = new ConnectionInfo(uuid(), "association", t, target);
                if (en.getValue()) c.destCardinality = "*";
                t.outgoingConnections.add(c);
                byPair.put(t.id + ">" + target.id, c);
                result.add(c);
            }
        }
    }

    private static boolean isRelated(List<ConnectionInfo> conns, TypeInfo a, TypeInfo b) {
        for (ConnectionInfo c : conns) {
            if (!c.isHierarchy() && !c.isComposition()) continue;
            if ((c.source == a && c.destination == b) || (c.source == b && c.destination == a)) return true;
        }
        return false;
    }

    private static boolean isMany(String type) {
        return type != null && (type.contains("[") || type.matches(".*\\b(List|Set|Collection|Map|Queue|Deque|Iterable)\\b.*"));
    }

    /** Типы проекта, упомянутые в строке типа (с учётом дженериков и массивов). */
    private List<TypeInfo> referencedTypes(String type) {
        List<TypeInfo> r = new ArrayList<>();
        for (String id : identifiers(type)) {
            List<TypeInfo> cands = bySimpleName.get(id);
            if (cands != null && cands.size() == 1 && !r.contains(cands.get(0))) r.add(cands.get(0));
        }
        return r;
    }

    private TypeInfo resolve(String typeRef) {
        if (typeRef == null || typeRef.isBlank()) return null;
        String withoutGenerics = typeRef.contains("<") ? typeRef.substring(0, typeRef.indexOf('<')) : typeRef;
        withoutGenerics = withoutGenerics.trim();

        TypeInfo byFqn = byQualifiedName.get(withoutGenerics);
        if (byFqn != null) return byFqn;

        String simple = simpleNameOf(withoutGenerics);
        List<TypeInfo> candidates = bySimpleName.get(simple);
        if (candidates != null && candidates.size() == 1) {
            return candidates.get(0);
        }
        return null;
    }

    private static String simpleNameOf(String typeRef) {
        int dot = typeRef.lastIndexOf('.');
        return dot >= 0 ? typeRef.substring(dot + 1) : typeRef;
    }

    /**
     * Трассировка связей {@link OrthoRouter}: линии идут по сетке 10px вокруг блоков, не пересекая их.
     */
    private void routeConnections(List<ConnectionInfo> connections) {
        int[][] boxes = new int[types.size()][];
        for (TypeInfo t : types) boxes[t.idx] = new int[]{t.x, t.y, t.w, t.h};
        List<int[]> edges = new ArrayList<>();
        for (ConnectionInfo c : connections) edges.add(new int[]{c.source.idx, c.destination.idx});
        boolean[] priority = new boolean[connections.size()];
        for (int i = 0; i < priority.length; i++) priority[i] = connections.get(i).isHierarchy();
        List<List<int[]>> routes = OrthoRouter.route(boxes, edges, priority);
        for (int i = 0; i < connections.size(); i++) connections.get(i).points.addAll(routes.get(i));
    }

    /**
     * Строит дерево настоящих Java-пакетов как вложенные Element type="package" (как того требует
     * метамодель umlfri2), только для типов верхнего уровня — вложенные (внутренние) типы остаются
     * детьми своего охватывающего типа и в дереве пакетов не участвуют.
     */
    private PackageNode buildPackageTree() {
        PackageNode root = new PackageNode(null);
        for (TypeInfo t : types) {
            if (t.parent != null) continue;
            PackageNode node = root;
            if (!t.pkg.isEmpty()) {
                for (String segment : t.pkg.split("\\.")) {
                    node = node.children.computeIfAbsent(segment, PackageNode::new);
                }
            }
            node.classes.add(t);
        }
        return root;
    }

    private String buildSolutionXml(String solutionId, String projectId) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version='1.0' encoding='UTF-8'?>\n");
        sb.append("<Solution xmlns=\"").append(MODEL_NS).append("\" id=\"").append(solutionId).append("\">\n");
        sb.append("  <Project id=\"").append(projectId).append("\"/>\n");
        sb.append("</Solution>");
        return sb.toString();
    }

    private String buildProjectXml(String projectId, String diagramId, String pkgId,
                                    PackageNode packageTree, List<ConnectionInfo> connections) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version='1.0' encoding='UTF-8'?>\n");
        sb.append("<Project xmlns=\"").append(MODEL_NS).append("\" id=\"").append(projectId).append("\">\n");
        sb.append("  <Info>\n");
        sb.append("    <Name name=\"").append(esc(projectName)).append("\"/>\n");
        sb.append("    <Metamodel id=\"").append(METAMODEL_ID).append("\" version=\"").append(METAMODEL_VERSION).append("\"/>\n");
        sb.append("  </Info>\n");
        sb.append("  <Element id=\"").append(pkgId).append("\" type=\"package\">\n");
        sb.append("    <Attribute id=\"name\" value=\"").append(esc(projectName)).append("\"/>\n");
        sb.append("    <Diagram id=\"").append(diagramId).append("\" type=\"class_diagram\">\n");
        sb.append("      <Attribute id=\"name\" value=\"").append(esc(projectName)).append("\"/>\n");

        for (TypeInfo t : types) {
            sb.append("      <Element id=\"").append(t.id).append("\" x=\"").append(t.x)
                    .append("\" y=\"").append(t.y)
                    .append("\" width=\"").append(t.w)
                    .append("\" height=\"").append(t.h).append("\"/>\n");
        }
        for (ConnectionInfo c : connections) {
            sb.append("      <Connection id=\"").append(c.id).append("\">\n");
            for (int[] p : c.points) {
                sb.append("        <Point x=\"").append(p[0]).append("\" y=\"").append(p[1]).append("\"/>\n");
            }
            sb.append("      </Connection>\n");
        }
        sb.append("    </Diagram>\n");

        for (PackageNode child : packageTree.children.values()) {
            appendPackageElement(sb, child, "    ");
        }
        for (TypeInfo t : packageTree.classes) {
            appendTypeElement(sb, t, "    ");
        }

        sb.append("  </Element>\n");
        sb.append("</Project>");
        return sb.toString();
    }

    private void appendPackageElement(StringBuilder sb, PackageNode node, String indent) {
        sb.append(indent).append("<Element id=\"").append(node.id).append("\" type=\"package\">\n");
        sb.append(indent).append("  <Attribute id=\"name\" value=\"").append(esc(node.name)).append("\"/>\n");
        for (PackageNode child : node.children.values()) {
            appendPackageElement(sb, child, indent + "  ");
        }
        for (TypeInfo t : node.classes) {
            appendTypeElement(sb, t, indent + "  ");
        }
        sb.append(indent).append("</Element>\n");
    }

    private void appendTypeElement(StringBuilder sb, TypeInfo t, String indent) {
        String typeName = mapKind(t.kind);
        sb.append(indent).append("<Element id=\"").append(t.id).append("\" type=\"").append(typeName).append("\">\n");
        sb.append(indent).append("  <Attribute id=\"name\" value=\"").append(esc(t.name)).append("\"/>\n");

        String stereotype = stereotypeFor(t);
        if (!stereotype.isEmpty()) {
            sb.append(indent).append("  <Attribute id=\"stereotype\" value=\"").append(esc(stereotype)).append("\"/>\n");
        }
        if (hasModifier(t.typeModifiers, "abstract") || "interface".equals(t.kind)) {
            sb.append(indent).append("  <Attribute id=\"abstract\" value=\"True\"/>\n");
        }

        String note = buildTypeNote(t);
        if (!note.isEmpty()) {
            sb.append(indent).append("  <Attribute id=\"note\" value=\"").append(esc(note)).append("\"/>\n");
        }

        appendFields(sb, t, indent + "  ");
        appendMethods(sb, t, indent + "  ");

        for (TypeInfo child : types) {
            if (child.parent == t) {
                appendTypeElement(sb, child, indent + "  ");
            }
        }

        for (ConnectionInfo c : t.outgoingConnections) {
            sb.append(indent).append("  <Connection id=\"").append(c.id).append("\" type=\"").append(c.type)
                    .append("\" to=\"").append(c.destination.id).append("\"");
            if (!"association".equals(c.type)) {
                sb.append("/>\n");
                continue;
            }
            sb.append(">\n");
            String in = indent + "    ";
            if (!c.name.isEmpty()) {
                sb.append(in).append("<Attribute id=\"name\" value=\"").append(esc(c.name)).append("\"/>\n");
            }
            if (!c.stereotype.isEmpty()) {
                sb.append(in).append("<Attribute id=\"stereotype\" value=\"").append(esc(c.stereotype)).append("\"/>\n");
            }
            if (!"toDestination".equals(c.direction)) {
                sb.append(in).append("<Attribute id=\"direction\" value=\"").append(c.direction).append("\"/>\n");
            }
            if (!c.destCardinality.isEmpty()) {
                sb.append(in).append("<Attribute id=\"destination\">\n");
                sb.append(in).append("  <Attribute id=\"cardinality\" value=\"").append(esc(c.destCardinality)).append("\"/>\n");
                sb.append(in).append("</Attribute>\n");
            }
            sb.append(indent).append("  </Connection>\n");
        }

        sb.append(indent).append("</Element>\n");
    }

    private void appendFields(StringBuilder sb, TypeInfo t, String indent) {
        if (t.fields.isEmpty()) return;
        sb.append(indent).append("<Attribute id=\"attributes\">\n");
        for (FieldInfo f : t.fields) {
            sb.append(indent).append("  <Item>\n");
            sb.append(indent).append("    <Attribute id=\"name\" value=\"").append(esc(f.name)).append("\"/>\n");
            if (f.type != null && !f.type.isBlank()) {
                sb.append(indent).append("    <Attribute id=\"type\" value=\"").append(esc(f.type)).append("\"/>\n");
            }
            String vis = visibility(f.modifiers);
            if (vis == null) vis = "~"; // у поля по умолчанию "-", поэтому package-private надо писать явно
            if (vis != null) {
                sb.append(indent).append("    <Attribute id=\"visibility\" value=\"").append(esc(vis)).append("\"/>\n");
            }
            if (hasModifier(f.modifiers, "static")) {
                sb.append(indent).append("    <Attribute id=\"static\" value=\"True\"/>\n");
            }
            if (hasModifier(f.modifiers, "final")) {
                sb.append(indent).append("    <Attribute id=\"stereotype\" value=\"final\"/>\n");
            }
            sb.append(indent).append("  </Item>\n");
        }
        sb.append(indent).append("</Attribute>\n");
    }

    private void appendMethods(StringBuilder sb, TypeInfo t, String indent) {
        if (t.methods.isEmpty()) return;
        sb.append(indent).append("<Attribute id=\"operations\">\n");
        for (MethodInfo m : t.methods) {
            sb.append(indent).append("  <Item>\n");
            sb.append(indent).append("    <Attribute id=\"name\" value=\"").append(esc(m.name)).append("\"/>\n");
            if (m.returnType != null && !m.returnType.isBlank()) {
                sb.append(indent).append("    <Attribute id=\"rtype\" value=\"").append(esc(m.returnType)).append("\"/>\n");
            }
            String vis = visibility(m.modifiers);
            if (vis == null && !"interface".equals(t.kind)) vis = "~"; // дефолт метамодели для операций — "+"
            if (vis != null) {
                sb.append(indent).append("    <Attribute id=\"visibility\" value=\"").append(esc(vis)).append("\"/>\n");
            }
            if (hasModifier(m.modifiers, "static")) {
                sb.append(indent).append("    <Attribute id=\"static\" value=\"True\"/>\n");
            }
            if (hasModifier(m.modifiers, "abstract")) {
                sb.append(indent).append("    <Attribute id=\"abstract\" value=\"True\"/>\n");
            }
            if (hasModifier(m.modifiers, "final")) {
                sb.append(indent).append("    <Attribute id=\"stereotype\" value=\"final\"/>\n");
            }
            if (m.params != null && !m.params.isEmpty()) {
                sb.append(indent).append("    <Attribute id=\"parameters\">\n");
                for (Param p : m.params) {
                    sb.append(indent).append("      <Item>\n");
                    sb.append(indent).append("        <Attribute id=\"name\" value=\"").append(esc(p.name())).append("\"/>\n");
                    if (p.type() != null && !p.type().isBlank()) {
                        sb.append(indent).append("        <Attribute id=\"type\" value=\"").append(esc(p.type())).append("\"/>\n");
                    }
                    sb.append(indent).append("      </Item>\n");
                }
                sb.append(indent).append("    </Attribute>\n");
            }
            sb.append(indent).append("  </Item>\n");
        }
        sb.append(indent).append("</Attribute>\n");
    }

    private String buildTypeNote(TypeInfo t) {
        List<String> parts = new ArrayList<>();
        if (t.external) parts.add("external library type");
        if (t.qualifiedName != null && !t.qualifiedName.equals(t.name)) {
            parts.add("FQN: " + t.qualifiedName);
        }
        List<String> extUnresolved = t.extendsTypes.stream()
                .filter(s -> !t.resolvedRelations.contains(s)).toList();
        List<String> implUnresolved = t.implementsTypes.stream()
                .filter(s -> !t.resolvedRelations.contains(s)).toList();
        if (!extUnresolved.isEmpty()) {
            parts.add("extends: " + String.join(", ", extUnresolved));
        }
        if (!implUnresolved.isEmpty()) {
            parts.add("implements: " + String.join(", ", implUnresolved));
        }
        if (t.annotations != null && !t.annotations.isEmpty()) {
            parts.add("annotations: @" + String.join(", @", t.annotations));
        }
        return String.join("\n", parts);
    }

    private static String stereotypeFor(TypeInfo t) {
        List<String> parts = new ArrayList<>();
        if ("interface".equals(t.kind)) parts.add("interface");
        else if ("enum".equals(t.kind)) parts.add("enum");
        else if ("record".equals(t.kind)) parts.add("record");
        if (hasModifier(t.typeModifiers, "final")) parts.add("final");
        return String.join(", ", parts);
    }

    private static String mapKind(String kind) {
        // В метамодели infjavauml есть только Element type="class"; interface/enum — тот же
        // class со stereotype.
        return "class";
    }

    private static String visibility(List<String> modifiers) {
        if (hasModifier(modifiers, "private")) return "-";
        if (hasModifier(modifiers, "protected")) return "#";
        if (hasModifier(modifiers, "public")) return "+";
        if (hasModifier(modifiers, "package")) return "~";
        return null; // package-private in Java; UMLfri may show empty
    }

    private static boolean hasModifier(List<String> modifiers, String mod) {
        if (modifiers == null) return false;
        for (String m : modifiers) {
            if (mod.equals(m)) return true;
        }
        return false;
    }

    private static void writeStoredEntry(ZipOutputStream zos, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setMethod(ZipEntry.STORED);
        e.setSize(data.length);
        e.setCompressedSize(data.length);
        CRC32 crc = new CRC32();
        crc.update(data);
        e.setCrc(crc.getValue());
        zos.putNextEntry(e);
        zos.write(data);
        zos.closeEntry();
    }

    private static void writeDeflatedEntry(ZipOutputStream zos, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setMethod(ZipEntry.DEFLATED);
        zos.putNextEntry(e);
        zos.write(data);
        zos.closeEntry();
    }

    private static String esc(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&apos;");
                case '\n' -> out.append("&#10;");
                case '\r' -> { }
                case '\t' -> out.append("&#9;");
                default -> {
                    if (c < 0x20) out.append(" ");
                    else out.append(c);
                }
            }
        }
        return out.toString();
    }

    private static String uuid() {
        return UUID.randomUUID().toString();
    }

    private static final class TypeInfo {
        final String id;
        final String kind;
        final String name;
        final String qualifiedName;
        final String pkg;
        final TypeInfo parent;
        final List<String> extendsTypes;
        final List<String> implementsTypes;
        final List<String> annotations;
        final List<String> typeModifiers;
        final List<FieldInfo> fields = new ArrayList<>();
        final List<MethodInfo> methods = new ArrayList<>();
        final List<ConnectionInfo> outgoingConnections = new ArrayList<>();
        final java.util.Set<String> resolvedRelations = new java.util.HashSet<>();

        final List<String> references = new ArrayList<>();
        boolean external;
        int idx, x, y, w, h;

        TypeInfo(String id, String kind, String name, String qualifiedName, String pkg, TypeInfo parent,
                 List<String> extendsTypes, List<String> implementsTypes, List<String> annotations,
                 List<String> typeModifiers) {
            this.id = id;
            this.kind = kind;
            this.name = name;
            this.qualifiedName = qualifiedName;
            this.pkg = pkg;
            this.parent = parent;
            this.extendsTypes = extendsTypes == null ? List.of() : List.copyOf(extendsTypes);
            this.implementsTypes = implementsTypes == null ? List.of() : List.copyOf(implementsTypes);
            this.annotations = annotations == null ? List.of() : List.copyOf(annotations);
            this.typeModifiers = typeModifiers == null ? List.of() : List.copyOf(typeModifiers);
        }
    }

    private static final class ConnectionInfo {
        final String id;
        final String type;
        final TypeInfo source;
        final TypeInfo destination;
        final List<int[]> points = new ArrayList<>();
        String name = "";
        String stereotype = "";
        String direction = "toDestination";
        String destCardinality = "";

        boolean isHierarchy() {
            return "generalisation".equals(type) || "implementation".equals(type);
        }

        boolean isComposition() {
            return "composition".equals(type);
        }

        ConnectionInfo(String id, String type, TypeInfo source, TypeInfo destination) {
            this.id = id;
            this.type = type;
            this.source = source;
            this.destination = destination;
        }
    }

    private static final class PackageNode {
        final String id = uuid();
        final String name;
        final Map<String, PackageNode> children = new LinkedHashMap<>();
        final List<TypeInfo> classes = new ArrayList<>();

        PackageNode(String name) {
            this.name = name;
        }
    }

    private record FieldInfo(String name, String type, List<String> modifiers) {}
    private record MethodInfo(String name, String returnType, List<Param> params, List<String> modifiers) {}
}
