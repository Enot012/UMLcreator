package org.example.output;

import org.example.diagram.ClassDiagram;
import org.example.diagram.DiagramNode;
import org.example.diagram.IdGenerator;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Дерево Java-пакетов: метамодель umlfri2 требует настоящих вложенных элементов {@code package}.
 * В дерево входят только типы верхнего уровня — вложенные остаются детьми охватывающего типа.
 */
final class PackageNode {
    final String id;
    final String name;
    final Map<String, PackageNode> children = new LinkedHashMap<>();
    final List<DiagramNode> classes = new ArrayList<>();

    private PackageNode(String id, String name) {
        this.id = id;
        this.name = name;
    }

    static PackageNode buildTree(ClassDiagram diagram, IdGenerator ids) {
        PackageNode root = new PackageNode(ids.next(), null);
        for (DiagramNode n : diagram.nodes()) {
            if (n.outer() != null) continue;
            PackageNode node = root;
            String pkg = n.type().packageName();
            if (!pkg.isEmpty()) {
                for (String segment : pkg.split("\\.")) {
                    node = node.children.computeIfAbsent(segment, s -> new PackageNode(ids.next(), s));
                }
            }
            node.classes.add(n);
        }
        return root;
    }
}
