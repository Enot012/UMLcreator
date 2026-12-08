package org.example.output;

import org.example.constants.ConnectionType;
import org.example.constants.Direction;
import org.example.constants.Modifier;
import org.example.constants.Visibility;
import org.example.diagram.ClassDiagram;
import org.example.diagram.ClassNotation;
import org.example.diagram.DiagramNode;
import org.example.diagram.IdGenerator;
import org.example.diagram.Relation;
import org.example.geometry.Point;
import org.example.geometry.Rect;
import org.example.model.FieldModel;
import org.example.model.MethodModel;
import org.example.model.Param;
import org.example.model.TypeModel;

import java.util.List;
import java.util.Set;

import static org.example.constants.FriFormat.*;

/** Строит XML файлов {@code solution.xml} и {@code project/<id>.xml} формата umlfri2. */
final class FriProjectXml {
    private final ClassDiagram diagram;
    private final String projectName;
    private final IdGenerator ids;

    FriProjectXml(ClassDiagram diagram, String projectName, IdGenerator ids) {
        this.diagram = diagram;
        this.projectName = projectName;
        this.ids = ids;
    }

    static String solution(String solutionId, String projectId) {
        return new XmlWriter()
                .open("Solution", "xmlns", XML_NAMESPACE, "id", solutionId)
                .empty("Project", "id", projectId)
                .close()
                .toString();
    }

    String project(String projectId) {
        PackageNode tree = PackageNode.buildTree(diagram, ids);
        XmlWriter xml = new XmlWriter();
        xml.open("Project", "xmlns", XML_NAMESPACE, "id", projectId);
        xml.open("Info");
        xml.empty("Name", "name", projectName);
        xml.empty("Metamodel", "id", METAMODEL_ID, "version", METAMODEL_VERSION);
        xml.close();

        xml.open("Element", "id", ids.next(), "type", ELEMENT_PACKAGE);
        attribute(xml, ATTR_NAME, projectName);
        writeDiagram(xml);
        tree.children.values().forEach(child -> writePackage(xml, child));
        tree.classes.forEach(node -> writeType(xml, node));
        xml.close();

        xml.close();
        return xml.toString();
    }

    // ----- диаграмма (положение блоков и линий) -----

    private void writeDiagram(XmlWriter xml) {
        xml.open("Diagram", "id", ids.next(), "type", DIAGRAM_CLASS);
        attribute(xml, ATTR_NAME, projectName);
        for (DiagramNode node : diagram.nodes()) {
            Rect b = node.bounds();
            xml.empty("Element", "id", node.id(), "x", str(b.x()), "y", str(b.y()),
                    "width", str(b.width()), "height", str(b.height()));
        }
        for (Relation r : diagram.relations()) {
            xml.open("Connection", "id", r.id());
            for (Point p : r.route()) xml.empty("Point", "x", str(p.x()), "y", str(p.y()));
            xml.close();
        }
        xml.close();
    }

    // ----- модель (пакеты, классы, связи) -----

    private void writePackage(XmlWriter xml, PackageNode node) {
        xml.open("Element", "id", node.id, "type", ELEMENT_PACKAGE);
        attribute(xml, ATTR_NAME, node.name);
        node.children.values().forEach(child -> writePackage(xml, child));
        node.classes.forEach(n -> writeType(xml, n));
        xml.close();
    }

    private void writeType(XmlWriter xml, DiagramNode node) {
        TypeModel t = node.type();
        // В метамодели только class; interface/enum/record — тот же class со стереотипом.
        xml.open("Element", "id", node.id(), "type", ELEMENT_CLASS);
        attribute(xml, ATTR_NAME, t.name());

        String stereotype = ClassNotation.stereotype(t);
        if (!stereotype.isEmpty()) attribute(xml, ATTR_STEREOTYPE, stereotype);
        if (t.modifiers().contains(Modifier.ABSTRACT) || t.isInterface()) attribute(xml, ATTR_ABSTRACT, TRUE);
        String note = ClassNotation.note(node);
        if (!note.isEmpty()) attribute(xml, ATTR_NOTE, note);

        writeFields(xml, t.fields());
        writeMethods(xml, t);
        diagram.nestedIn(node).forEach(child -> writeType(xml, child));
        node.outgoing().forEach(r -> writeConnection(xml, r));
        xml.close();
    }

    private void writeFields(XmlWriter xml, List<FieldModel> fields) {
        if (fields.isEmpty()) return;
        xml.open("Attribute", "id", ATTR_ATTRIBUTES);
        for (FieldModel f : fields) {
            xml.open("Item");
            attribute(xml, ATTR_NAME, f.name());
            if (notBlank(f.type())) attribute(xml, ATTR_TYPE, f.type());
            // у поля по умолчанию «-», поэтому package-private надо писать явно
            attribute(xml, ATTR_VISIBILITY, Visibility.of(f.modifiers()).symbol());
            writeFlags(xml, f.modifiers(), false);
            xml.close();
        }
        xml.close();
    }

    private void writeMethods(XmlWriter xml, TypeModel t) {
        if (t.methods().isEmpty()) return;
        xml.open("Attribute", "id", ATTR_OPERATIONS);
        for (MethodModel m : t.methods()) {
            xml.open("Item");
            attribute(xml, ATTR_NAME, m.name());
            if (notBlank(m.returnType())) attribute(xml, ATTR_RETURN_TYPE, m.returnType());
            // дефолт метамодели для операций — «+»; у интерфейса без модификатора его и оставляем
            Visibility.explicit(m.modifiers()).or(() -> t.isInterface()
                    ? java.util.Optional.empty() : java.util.Optional.of(Visibility.PACKAGE))
                    .ifPresent(v -> attribute(xml, ATTR_VISIBILITY, v.symbol()));
            writeFlags(xml, m.modifiers(), true);
            writeParams(xml, m.params());
            xml.close();
        }
        xml.close();
    }

    /** static / abstract / final (как стереотип) — общие для полей и методов. */
    private static void writeFlags(XmlWriter xml, Set<Modifier> mods, boolean abstractAllowed) {
        if (mods.contains(Modifier.STATIC)) attribute(xml, ATTR_STATIC, TRUE);
        if (abstractAllowed && mods.contains(Modifier.ABSTRACT)) attribute(xml, ATTR_ABSTRACT, TRUE);
        if (mods.contains(Modifier.FINAL)) attribute(xml, ATTR_STEREOTYPE, STEREOTYPE_FINAL);
    }

    private static void writeParams(XmlWriter xml, List<Param> params) {
        if (params.isEmpty()) return;
        xml.open("Attribute", "id", ATTR_PARAMETERS);
        for (Param p : params) {
            xml.open("Item");
            attribute(xml, ATTR_NAME, p.name());
            if (notBlank(p.type())) attribute(xml, ATTR_TYPE, p.type());
            xml.close();
        }
        xml.close();
    }

    private static void writeConnection(XmlWriter xml, Relation r) {
        if (r.type() != ConnectionType.ASSOCIATION) {
            xml.empty("Connection", "id", r.id(), "type", r.type().xmlName(), "to", r.destination().id());
            return;
        }
        xml.open("Connection", "id", r.id(), "type", r.type().xmlName(), "to", r.destination().id());
        if (r.direction() != Direction.TO_DESTINATION) attribute(xml, ATTR_DIRECTION, r.direction().xmlName());
        if (!r.destinationCardinality().isEmpty()) {
            xml.open("Attribute", "id", ATTR_DESTINATION);
            attribute(xml, ATTR_CARDINALITY, r.destinationCardinality());
            xml.close();
        }
        xml.close();
    }

    private static void attribute(XmlWriter xml, String id, String value) {
        xml.empty("Attribute", "id", id, "value", value);
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    private static String str(int v) {
        return Integer.toString(v);
    }
}
