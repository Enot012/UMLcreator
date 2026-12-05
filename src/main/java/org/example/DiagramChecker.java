package org.example;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Проверяет полноту UML-диаграммы (.frip2) относительно Java-исходников: все ли типы, поля, методы
 * и конструкторы присутствуют, совпадают ли типы, параметры, видимость, static/abstract/final
 * и связи extends/implements. Все расхождения собираются в список строк.
 */
public class DiagramChecker {

    // ---------- модель исходников ----------

    private static final class SrcType {
        String kind, name, qn, outerQn;
        List<String> ext, impl, mods;
        final List<SrcField> fields = new ArrayList<>();
        final List<SrcMethod> methods = new ArrayList<>();
        boolean isInterface() { return "interface".equals(kind); }
    }

    private record SrcField(String name, String type, List<String> mods) {}
    private record SrcMethod(String name, String rtype, List<Param> params, List<String> mods) {
        String signature() { return name + "(" + typesOf(params) + ")"; }
    }

    /** Собирает модель исходников из событий ProjectWalker. */
    private static final class Collector implements ModelListener {
        final Map<String, SrcType> types = new LinkedHashMap<>();
        private final java.util.ArrayDeque<SrcType> stack = new java.util.ArrayDeque<>();

        public void startPackage(String name) {}
        public void startType(String kind, String name, String qn, List<String> ext, List<String> impl,
                              List<String> annotations, List<String> mods) {
            SrcType t = new SrcType();
            t.kind = kind; t.name = name; t.qn = qn == null || qn.isBlank() ? name : qn;
            t.ext = ext; t.impl = impl; t.mods = mods;
            if (!stack.isEmpty()) t.outerQn = stack.peekLast().qn;
            types.put(t.qn, t);
            stack.addLast(t);
        }
        public void field(String name, String type, List<String> mods) {
            if (!stack.isEmpty()) stack.peekLast().fields.add(new SrcField(name, type, mods));
        }
        public void method(String name, String rt, List<Param> params, List<String> mods) {
            if (!stack.isEmpty()) stack.peekLast().methods.add(new SrcMethod(name, rt, params, mods));
        }
        public void endType() { if (!stack.isEmpty()) stack.removeLast(); }
        public void endPackage() {}
        public void finish() {}
    }

    // ---------- модель диаграммы ----------

    private static final class DType {
        String id, key;
        final Map<String, String> attrs = new HashMap<>();
        final List<Map<String, String>> fields = new ArrayList<>();
        final List<DOp> ops = new ArrayList<>();
        final List<String[]> conns = new ArrayList<>(); // {type, toId}
    }

    private static final class DOp {
        final Map<String, String> attrs = new HashMap<>();
        final List<Map<String, String>> params = new ArrayList<>();
        String signature() {
            return attrs.getOrDefault("name", "") + "("
                    + String.join(",", params.stream().map(p -> norm(p.get("type"))).toList()) + ")";
        }
    }

    // ---------- проверка ----------

    private final List<String> problems = new ArrayList<>();
    private final Map<String, DType> dTypes = new LinkedHashMap<>();
    private final Set<String> diagramIds = new HashSet<>();

    /**
     * Выполняет проверку.
     *
     * @param srcDir      каталог исходников
     * @param compiledDir каталог скомпилированных классов (может быть null)
     * @param diagram     файл .frip2
     * @return список найденных расхождений (пустой, если всё сходится)
     */
    public static List<String> check(String srcDir, String compiledDir, Path diagram) throws Exception {
        Collector src = new Collector();
        ProjectWalker.walk(srcDir, compiledDir, src);
        DiagramChecker c = new DiagramChecker();
        c.readDiagram(diagram);
        c.compare(src);
        return c.problems;
    }

    private void compare(Collector src) {
        for (SrcType s : src.types.values()) {
            DType d = dTypes.get(s.qn);
            if (d == null) {
                problems.add("[" + s.qn + "] класс отсутствует на диаграмме");
                continue;
            }
            if (!diagramIds.contains(d.id)) {
                problems.add("[" + s.qn + "] класс есть в модели, но не размещён на class_diagram");
            }
            compareType(s, d, src);
        }
        for (String key : dTypes.keySet()) {
            if (!src.types.containsKey(key) && !isExternal(dTypes.get(key))) {
                problems.add("[" + key + "] класс есть на диаграмме, но отсутствует в исходниках");
            }
        }
    }

    private void compareType(SrcType s, DType d, Collector src) {
        String w = s.qn;

        // стереотип
        Set<String> expSt = new java.util.TreeSet<>();
        if (!"class".equals(s.kind)) expSt.add(s.kind);
        if (s.mods.contains("final")) expSt.add("final");
        Set<String> actSt = new java.util.TreeSet<>();
        for (String x : d.attrs.getOrDefault("stereotype", "").split(",")) {
            if (!x.isBlank()) actSt.add(x.trim());
        }
        for (String x : expSt) if (!actSt.contains(x)) problems.add("[" + w + "] не хватает стереотипа «" + x + "»");
        for (String x : actSt) if (!expSt.contains(x)) problems.add("[" + w + "] лишний стереотип «" + x + "»");

        // abstract
        boolean expAbs = s.mods.contains("abstract") || s.isInterface();
        boolean actAbs = isTrue(d.attrs.get("abstract"));
        if (expAbs && !actAbs) problems.add("[" + w + "] не отмечен как abstract");
        if (!expAbs && actAbs) problems.add("[" + w + "] отмечен как abstract, но в исходниках это не так");

        if (s.outerQn != null) {
            DType outer = dTypes.get(s.outerQn);
            boolean ok = outer != null && d.conns.stream()
                    .anyMatch(c -> c[0].equals("composition") && c[1].equals(outer.id));
            if (!ok) problems.add("[" + w + "] нет связи composition с внешним классом " + s.outerQn);
        }
        compareRelations(s, d, src, s.ext, "generalisation", "extends");
        compareRelations(s, d, src, s.impl, "implementation", "implements");
        compareFields(s, d);
        compareMethods(s, d);
    }

    private void compareRelations(SrcType s, DType d, Collector src, List<String> refs, String connType, String word) {
        for (String ref : refs) {
            SrcType target = resolve(src, ref);
            if (target != null) {
                DType dt = dTypes.get(target.qn);
                boolean ok = dt != null && d.conns.stream()
                        .anyMatch(c -> c[0].equals(connType) && c[1].equals(dt.id));
                if (!ok) problems.add("[" + s.qn + "] нет связи " + connType + " (" + word + " " + ref + ")");
            } else {
                // библиотечный тип: отдельный блок на диаграмме и связь к нему (либо упоминание в note)
                String bare = (ref.contains("<") ? ref.substring(0, ref.indexOf('<')) : ref).trim();
                DType ext = dTypes.get(bare.substring(bare.lastIndexOf('.') + 1));
                boolean ok = ext != null && isExternal(ext) && d.conns.stream()
                        .anyMatch(c -> c[0].equals(connType) && c[1].equals(ext.id));
                if (!ok && !d.attrs.getOrDefault("note", "").contains(ref)) {
                    problems.add("[" + s.qn + "] нет блока и связи " + connType + " для библиотечного типа «" + ref + "» (" + word + ")");
                }
            }
        }
    }

    private static boolean isExternal(DType d) {
        return d != null && d.attrs.getOrDefault("note", "").startsWith("external library type");
    }

    private static SrcType resolve(Collector src, String ref) {
        String r = ref.contains("<") ? ref.substring(0, ref.indexOf('<')).trim() : ref.trim();
        SrcType byFqn = src.types.get(r);
        if (byFqn != null) return byFqn;
        String simple = r.substring(r.lastIndexOf('.') + 1);
        SrcType found = null;
        for (SrcType t : src.types.values()) {
            if (t.name.equals(simple)) {
                if (found != null) return null;
                found = t;
            }
        }
        return found;
    }

    private void compareFields(SrcType s, DType d) {
        Map<String, Map<String, String>> actual = new LinkedHashMap<>();
        for (Map<String, String> f : d.fields) actual.put(f.getOrDefault("name", ""), f);
        for (SrcField f : s.fields) {
            String w = s.qn + "." + f.name();
            Map<String, String> a = actual.remove(f.name());
            if (a == null) { problems.add("[" + w + "] поле отсутствует на диаграмме"); continue; }
            if (!norm(f.type()).equals(norm(a.get("type")))) {
                problems.add("[" + w + "] тип поля: в коде «" + f.type() + "», на диаграмме «" + nz(a.get("type")) + "»");
            }
            List<String> mods = s.isInterface() ? withAll(f.mods(), "public", "static", "final") : f.mods();
            String ev = visibility(mods, false);
            String av = a.getOrDefault("visibility", "-"); // в метамодели у поля по умолчанию первое значение "-"
            if (!ev.equals(av)) {
                problems.add("[" + w + "] видимость поля: в коде «" + show(ev) + "», на диаграмме «" + show(av) + "»");
            }
            compareFlags(w, mods, a, true);
        }
        for (String name : actual.keySet()) {
            problems.add("[" + s.qn + "." + name + "] поле есть на диаграмме, но отсутствует в исходниках");
        }
    }

    private void compareMethods(SrcType s, DType d) {
        List<DOp> remaining = new ArrayList<>(d.ops);
        List<SrcMethod> unmatched = new ArrayList<>();

        for (SrcMethod m : s.methods) {
            DOp hit = null;
            for (DOp o : remaining) {
                if (o.signature().equals(norm(m.signature()))) { hit = o; break; }
            }
            if (hit == null) unmatched.add(m); else { remaining.remove(hit); compareMethod(s, m, hit); }
        }

        // не нашлось по сигнатуре: если по имени пара 1:1 — это несовпадение параметров, иначе пропуск/лишнее
        for (SrcMethod m : unmatched) {
            List<DOp> sameName = remaining.stream()
                    .filter(o -> o.attrs.getOrDefault("name", "").equals(m.name())).toList();
            long srcSameName = unmatched.stream().filter(x -> x.name().equals(m.name())).count();
            String w = s.qn + "." + m.name();
            if (sameName.size() == 1 && srcSameName == 1) {
                DOp o = sameName.get(0);
                remaining.remove(o);
                problems.add("[" + w + "] параметры: в коде (" + paramsText(m.params()) + "), на диаграмме ("
                        + String.join(", ", o.params.stream().map(p -> nz(p.get("name")) + ": " + nz(p.get("type"))).toList()) + ")");
                compareMethod(s, m, o);
            } else {
                problems.add("[" + s.qn + "] " + (m.rtype().equals(m.name()) ? "конструктор " : "метод ")
                        + m.name() + "(" + paramsText(m.params()) + ") отсутствует на диаграмме");
            }
        }
        for (DOp o : remaining) {
            problems.add("[" + s.qn + "] метод " + o.attrs.getOrDefault("name", "?") + "(" + String.join(", ",
                    o.params.stream().map(p -> nz(p.get("type"))).toList()) + ") есть на диаграмме, но отсутствует в исходниках");
        }
    }

    private void compareMethod(SrcType s, SrcMethod m, DOp o) {
        String w = s.qn + "." + m.signature();
        boolean ctor = m.rtype().equals(m.name());

        String art = o.attrs.get("rtype");
        if (art == null || art.isBlank()) {
            problems.add("[" + w + "] не указан тип возврата (в коде «" + m.rtype() + "»)");
        } else if (!norm(art).equals(norm(m.rtype()))) {
            problems.add("[" + w + "] тип возврата: в коде «" + m.rtype() + "», на диаграмме «" + art + "»");
        }

        List<String> mods = s.isInterface() ? implicitInterfaceMethodMods(m.mods()) : m.mods();
        String ev = visibility(mods, true);
        String av = o.attrs.getOrDefault("visibility", "+"); // в метамодели по умолчанию "+"
        if (!ev.equals(av)) {
            problems.add("[" + w + "] видимость: в коде «" + show(ev) + "», на диаграмме «" + show(av) + "»");
        }
        compareFlags(w, mods, o.attrs, !ctor);

        // имена параметров (типы уже совпали по сигнатуре)
        for (int i = 0; i < m.params().size() && i < o.params.size(); i++) {
            String en = m.params().get(i).name();
            String an = nz(o.params.get(i).get("name"));
            if (!en.equals(an)) {
                problems.add("[" + w + "] имя параметра №" + (i + 1) + ": в коде «" + en + "», на диаграмме «" + an + "»");
            }
        }
    }

    private void compareFlags(String w, List<String> mods, Map<String, String> a, boolean checkAbstract) {
        compareFlag(w, "static", mods.contains("static"), isTrue(a.get("static")));
        boolean actFinal = Arrays.stream(a.getOrDefault("stereotype", "").split(","))
                .anyMatch(x -> x.trim().equals("final"));
        compareFlag(w, "final (стереотип)", mods.contains("final"), actFinal);
        if (checkAbstract && mods.contains("abstract") && !isTrue(a.get("abstract"))) {
            problems.add("[" + w + "] не отмечен как abstract");
        }
        if (checkAbstract && !mods.contains("abstract") && isTrue(a.get("abstract"))) {
            problems.add("[" + w + "] отмечен как abstract, но в исходниках это не так");
        }
    }

    private void compareFlag(String w, String what, boolean exp, boolean act) {
        if (exp && !act) problems.add("[" + w + "] не отмечен " + what);
        if (!exp && act) problems.add("[" + w + "] лишняя отметка " + what);
    }

    // ---------- вспомогательное ----------

    private static List<String> implicitInterfaceMethodMods(List<String> mods) {
        List<String> r = new ArrayList<>(mods);
        if (!r.contains("private") && !r.contains("public")) r.add("public");
        return r;
    }

    private static List<String> withAll(List<String> mods, String... extra) {
        List<String> r = new ArrayList<>(mods);
        for (String e : extra) if (!r.contains(e)) r.add(e);
        return r;
    }

    /** Ожидаемая видимость; package-private для метода — «~», для поля — «~» (допускается и пусто). */
    private static String visibility(List<String> mods, boolean method) {
        if (mods.contains("private")) return "-";
        if (mods.contains("protected")) return "#";
        if (mods.contains("public")) return "+";
        return "~";
    }

    private static String show(String v) { return v.isEmpty() ? "(нет)" : v; }
    private static String nz(String s) { return s == null ? "" : s; }
    private static boolean isTrue(String s) { return "True".equalsIgnoreCase(s) || "true".equalsIgnoreCase(s); }
    private static String norm(String s) { return s == null ? "" : s.replaceAll("\\s+", ""); }
    private static String typesOf(List<Param> ps) {
        return String.join(",", ps.stream().map(p -> p.type().replaceAll("\\s+", "")).toList());
    }
    private static String paramsText(List<Param> ps) {
        return String.join(", ", ps.stream().map(p -> p.name() + ": " + p.type()).toList());
    }

    // ---------- чтение .frip2 ----------

    private void readDiagram(Path file) throws Exception {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            ZipEntry entry = zip.stream()
                    .filter(e -> e.getName().startsWith("project/") && e.getName().endsWith(".xml"))
                    .findFirst().orElseThrow(() -> new IllegalStateException("В архиве нет project/*.xml: " + file));
            Document doc;
            try (InputStream in = zip.getInputStream(entry)) {
                doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            }
            Element project = doc.getDocumentElement();

            for (Element diagram : descendants(project, "Diagram")) {
                for (Element e : children(diagram, "Element")) diagramIds.add(e.getAttribute("id"));
            }
            for (Element root : children(project, "Element")) {
                for (Element child : children(root, "Element")) readElement(child, "", null);
            }
        }
    }

    private void readElement(Element e, String pkgPath, String outerKey) {
        String type = e.getAttribute("type");
        if ("package".equals(type)) {
            String name = valueOf(e, "name");
            String path = pkgPath.isEmpty() ? name : pkgPath + "." + name;
            for (Element c : children(e, "Element")) readElement(c, path, null);
            return;
        }
        if (!"class".equals(type)) return;

        DType t = new DType();
        t.id = e.getAttribute("id");
        String name = valueOf(e, "name");
        t.key = outerKey != null ? outerKey + "." + name : (pkgPath.isEmpty() ? name : pkgPath + "." + name);

        for (Element a : children(e, "Attribute")) {
            String id = a.getAttribute("id");
            if (children(a, "Item").isEmpty() && a.hasAttribute("value")) t.attrs.put(id, a.getAttribute("value"));
            if ("attributes".equals(id)) {
                for (Element item : children(a, "Item")) t.fields.add(attrMap(item));
            } else if ("operations".equals(id)) {
                for (Element item : children(a, "Item")) {
                    DOp op = new DOp();
                    op.attrs.putAll(attrMap(item));
                    for (Element pa : children(item, "Attribute")) {
                        if ("parameters".equals(pa.getAttribute("id"))) {
                            for (Element p : children(pa, "Item")) op.params.add(attrMap(p));
                        }
                    }
                    t.ops.add(op);
                }
            }
        }
        for (Element c : children(e, "Connection")) {
            t.conns.add(new String[]{c.getAttribute("type"), c.getAttribute("to")});
        }
        dTypes.put(t.key, t);
        for (Element c : children(e, "Element")) readElement(c, pkgPath, t.key);
    }

    private static Map<String, String> attrMap(Element item) {
        Map<String, String> m = new HashMap<>();
        for (Element a : children(item, "Attribute")) {
            if (a.hasAttribute("value")) m.put(a.getAttribute("id"), a.getAttribute("value"));
        }
        return m;
    }

    private static String valueOf(Element e, String attrId) {
        for (Element a : children(e, "Attribute")) {
            if (attrId.equals(a.getAttribute("id"))) return a.getAttribute("value");
        }
        return "";
    }

    private static List<Element> children(Element e, String tag) {
        List<Element> r = new ArrayList<>();
        for (Node n = e.getFirstChild(); n != null; n = n.getNextSibling()) {
            if (n instanceof Element c && c.getTagName().equals(tag)) r.add(c);
        }
        return r;
    }

    private static List<Element> descendants(Element e, String tag) {
        List<Element> r = new ArrayList<>();
        NodeList nl = e.getElementsByTagName(tag);
        for (int i = 0; i < nl.getLength(); i++) r.add((Element) nl.item(i));
        return r;
    }
}
