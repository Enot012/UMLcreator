package org.example.check;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;

import javax.xml.parsers.DocumentBuilderFactory;
import java.io.InputStream;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import static org.example.constants.FriFormat.*;

/** Читает архив .frip2 в {@link DiagramSnapshot}. */
final class DiagramReader {

    DiagramSnapshot read(Path file) throws Exception {
        try (ZipFile zip = new ZipFile(file.toFile())) {
            Element project = parseProject(zip, file);

            Set<String> placed = new HashSet<>();
            for (Element diagram : descendants(project, "Diagram")) {
                for (Element e : children(diagram, "Element")) placed.add(e.getAttribute("id"));
            }
            DiagramSnapshot snapshot = new DiagramSnapshot(placed);
            for (Element root : children(project, "Element")) {
                for (Element child : children(root, "Element")) readElement(snapshot, child, "", null);
            }
            return snapshot;
        }
    }

    private static Element parseProject(ZipFile zip, Path file) throws Exception {
        ZipEntry entry = zip.stream()
                .filter(e -> e.getName().startsWith(PROJECT_ENTRY_PREFIX) && e.getName().endsWith(PROJECT_ENTRY_SUFFIX))
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("В архиве нет project/*.xml: " + file));
        try (InputStream in = zip.getInputStream(entry)) {
            Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(in);
            return doc.getDocumentElement();
        }
    }

    private void readElement(DiagramSnapshot snapshot, Element e, String pkgPath, String outerKey) {
        String type = e.getAttribute("type");
        if (ELEMENT_PACKAGE.equals(type)) {
            String name = valueOf(e, ATTR_NAME);
            String path = pkgPath.isEmpty() ? name : pkgPath + "." + name;
            for (Element c : children(e, "Element")) readElement(snapshot, c, path, null);
            return;
        }
        if (!ELEMENT_CLASS.equals(type)) return;

        String name = valueOf(e, ATTR_NAME);
        String key = outerKey != null ? outerKey + "." + name : (pkgPath.isEmpty() ? name : pkgPath + "." + name);
        DiagramSnapshot.ClassElement cls = new DiagramSnapshot.ClassElement(e.getAttribute("id"), key);

        for (Element a : children(e, "Attribute")) {
            String id = a.getAttribute("id");
            if (children(a, "Item").isEmpty() && a.hasAttribute("value")) cls.attrs.put(id, a.getAttribute("value"));
            if (ATTR_ATTRIBUTES.equals(id)) {
                for (Element item : children(a, "Item")) cls.fields.add(attributeMap(item));
            } else if (ATTR_OPERATIONS.equals(id)) {
                for (Element item : children(a, "Item")) cls.operations.add(readOperation(item));
            }
        }
        for (Element c : children(e, "Connection")) {
            cls.connections.add(new DiagramSnapshot.Connection(c.getAttribute("type"), c.getAttribute("to")));
        }
        snapshot.classes.put(cls.key, cls);
        for (Element c : children(e, "Element")) readElement(snapshot, c, pkgPath, cls.key);
    }

    private static DiagramSnapshot.Operation readOperation(Element item) {
        DiagramSnapshot.Operation op = new DiagramSnapshot.Operation();
        op.attrs.putAll(attributeMap(item));
        for (Element pa : children(item, "Attribute")) {
            if (ATTR_PARAMETERS.equals(pa.getAttribute("id"))) {
                for (Element p : children(pa, "Item")) op.params.add(attributeMap(p));
            }
        }
        return op;
    }

    private static Map<String, String> attributeMap(Element item) {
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
