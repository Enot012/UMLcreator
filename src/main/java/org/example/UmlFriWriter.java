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
     *   например "Base<T>", "Runnable", "Override".
     * - field(name, type, modifiers): type = JavaParser getTypeAsString(), например "String", "List<Param>",
     *   "Map<String, Object>"; modifiers = ключевые слова JavaParser, например ["private","static","final"].
     * - method(name, returnType, params, modifiers): name = "new"/ctor в JavaParser? нет, для методов getNameAsString(),
     *   для конструкторов ProjectWalker сейчас не ловит ConstructorDeclaration отдельно; returnType = getTypeAsString(),
     *   например "void", "List<String>"; params = Param(name,type), type как getTypeAsString();
     *   modifiers = ["public","static"...].
     * - События идут в порядке обхода AST: package -> type -> field/method/вложенный type -> endType -> endPackage.
     */

    private static final String MODEL_NS = "http://umlfri.org/v2/model.xsd";
    private static final String METAMODEL_ID = "urn:umlfri.org:metamodel:infjavauml";
    private static final String METAMODEL_VERSION = "0.2.0";

    private static final int COLS = 4;
    private static final int X0 = 40;
    private static final int Y0 = 40;
    private static final int W = 420;
    private static final int H = 380;
    private static final int GAP_X = 40;
    private static final int GAP_Y = 80;

    private final Path outFile;
    private final String projectName;
    private final List<TypeInfo> types = new ArrayList<>();
    private final Map<String, TypeInfo> byQualifiedName = new LinkedHashMap<>();
    private final Deque<TypeInfo> stack = new ArrayDeque<>();
    private String currentPackage = "";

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
                          List<String> annotations) {
        String qn = qualifiedName == null || qualifiedName.isBlank() ? name : qualifiedName;
        TypeInfo parent = stack.peekLast();
        TypeInfo info = new TypeInfo(uuid(), kind, name, qn, currentPackage, parent, extendsTypes, implementsTypes, annotations);
        types.add(info);
        byQualifiedName.put(qn, info);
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

        String projectId = uuid();
        String diagramId = uuid();
        String pkgId = uuid();

        String projectXml = buildProjectXml(projectId, diagramId, pkgId);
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

    private String buildSolutionXml(String solutionId, String projectId) {
        StringBuilder sb = new StringBuilder();
        sb.append("<?xml version='1.0' encoding='UTF-8'?>\n");
        sb.append("<Solution xmlns=\"").append(MODEL_NS).append("\" id=\"").append(solutionId).append("\">\n");
        sb.append("  <Project id=\"").append(projectId).append("\"/>\n");
        sb.append("</Solution>");
        return sb.toString();
    }

    private String buildProjectXml(String projectId, String diagramId, String pkgId) {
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

        for (int i = 0; i < types.size(); i++) {
            TypeInfo t = types.get(i);
            int col = i % COLS;
            int row = i / COLS;
            int x = X0 + col * (W + GAP_X);
            int y = Y0 + row * (H + GAP_Y);
            sb.append("      <Element id=\"").append(t.id).append("\" x=\"").append(x)
                    .append("\" y=\"").append(y)
                    .append("\" width=\"").append(W)
                    .append("\" height=\"").append(H).append("\"/>\n");
        }
        sb.append("    </Diagram>\n");

        for (TypeInfo t : types) {
            if (t.parent == null) {
                appendTypeElement(sb, t, "    ");
            }
        }

        sb.append("  </Element>\n");
        sb.append("</Project>");
        return sb.toString();
    }

    private void appendTypeElement(StringBuilder sb, TypeInfo t, String indent) {
        String typeName = mapKind(t.kind);
        sb.append(indent).append("<Element id=\"").append(t.id).append("\" type=\"").append(typeName).append("\">\n");
        sb.append(indent).append("  <Attribute id=\"name\" value=\"").append(esc(t.name)).append("\"/>\n");

        String stereotype = stereotypeFor(t);
        if (!stereotype.isEmpty()) {
            sb.append(indent).append("  <Attribute id=\"stereotype\" value=\"").append(esc(stereotype)).append("\"/>\n");
        }
        if (t.hasModifier("abstract") || "interface".equals(t.kind)) {
            sb.append(indent).append("  <Attribute id=\"abstract\" value=\"True\"/>\n");
        }

        String note = buildTypeNote(t);
        if (!note.isEmpty()) {
            sb.append(indent).append("  <Attribute id=\"note\" value=\"").append(esc(note)).append("\"/>\n");
        }

        appendFields(sb, t, indent + "  ");
        appendMethods(sb, t, indent + "  ");

        for (TypeInfo child  : types) {
            if (child.parent == t) {
                appendTypeElement(sb, child, indent + "  ");
            }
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
            if (vis != null) {
                sb.append(indent).append("    <Attribute id=\"visibility\" value=\"").append(esc(vis)).append("\"/>\n");
            }
            if (hasModifier(f.modifiers, "static")) {
                sb.append(indent).append("    <Attribute id=\"static\" value=\"True\"/>\n");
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
            if (m.returnType != null && !m.returnType.isBlank() && !"void".equals(m.returnType)) {
                sb.append(indent).append("    <Attribute id=\"rtype\" value=\"").append(esc(m.returnType)).append("\"/>\n");
            }
            String vis = visibility(m.modifiers);
            if (vis != null) {
                sb.append(indent).append("    <Attribute id=\"visibility\" value=\"").append(esc(vis)).append("\"/>\n");
            }
            if (hasModifier(m.modifiers, "static")) {
                sb.append(indent).append("    <Attribute id=\"static\" value=\"True\"/>\n");
            }
            if (hasModifier(m.modifiers, "abstract")) {
                sb.append(indent).append("    <Attribute id=\"abstract\" value=\"True\"/>\n");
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
        if (t.qualifiedName != null && !t.qualifiedName.equals(t.name)) {
            parts.add("FQN: " + t.qualifiedName);
        }
        if (t.extendsTypes != null && !t.extendsTypes.isEmpty()) {
            parts.add("extends: " + String.join(", ", t.extendsTypes));
        }
        if (t.implementsTypes != null && !t.implementsTypes.isEmpty()) {
            parts.add("implements: " + String.join(", ", t.implementsTypes));
        }
        if (t.annotations != null && !t.annotations.isEmpty()) {
            parts.add("annotations: @" + String.join(", @", t.annotations));
        }
        return String.join("\n", parts);
    }

    private static String stereotypeFor(TypeInfo t) {
        if ("interface".equals(t.kind)) return "interface";
        if ("enum".equals(t.kind)) return "enum";
        return "";
    }

    private static String mapKind(String kind) {
        // infjavauml metamodel has "class" element; interface/enum are represented as class with stereotype.
        return "class";
    }

    private static String visibility(List<String> modifiers) {
        if (hasModifier(modifiers, "private")) return "-";
        if (hasModifier(modifiers, "protected")) return "#";
        if (hasModifier(modifiers, "public")) return "+";
        if (hasModifier(modifiers, "package") || hasModifier(modifiers, "default")) return "~";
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
        final List<FieldInfo> fields = new ArrayList<>();
        final List<MethodInfo> methods = new ArrayList<>();

        TypeInfo(String id, String kind, String name, String qualifiedName, String pkg, TypeInfo parent,
                 List<String> extendsTypes, List<String> implementsTypes, List<String> annotations) {
            this.id = id;
            this.kind = kind;
            this.name = name;
            this.qualifiedName = qualifiedName;
            this.pkg = pkg;
            this.parent = parent;
            this.extendsTypes = extendsTypes == null ? List.of() : List.copyOf(extendsTypes);
            this.implementsTypes = implementsTypes == null ? List.of() : List.copyOf(implementsTypes);
            this.annotations = annotations == null ? List.of() : List.copyOf(annotations);
        }

        boolean hasModifier(String mod) {
            return "interface".equals(kind) && "abstract".equals(mod); // for kind-based abstract
        }
    }

    private record FieldInfo(String name, String type, List<String> modifiers) {}
    private record MethodInfo(String name, String returnType, List<Param> params, List<String> modifiers) {}
}
