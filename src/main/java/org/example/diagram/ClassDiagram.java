package org.example.diagram;

import org.example.model.TypeModel;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Готовая диаграмма классов: блоки с координатами и связи с маршрутами. */
public final class ClassDiagram {
    private final List<DiagramNode> nodes;
    private final List<Relation> relations;
    private final Map<TypeModel, DiagramNode> byType = new HashMap<>();

    ClassDiagram(List<DiagramNode> nodes, List<Relation> relations) {
        this.nodes = List.copyOf(nodes);
        this.relations = List.copyOf(relations);
        for (int i = 0; i < this.nodes.size(); i++) {
            this.nodes.get(i).setIndex(i);
            byType.put(this.nodes.get(i).type(), this.nodes.get(i));
        }
    }

    /** Блоки: сначала типы проекта в порядке объявления, затем библиотечные. */
    public List<DiagramNode> nodes() { return nodes; }

    public List<Relation> relations() { return relations; }

    /** Блок типа проекта; {@code null}, если такого типа на диаграмме нет. */
    public DiagramNode nodeOf(TypeModel type) { return byType.get(type); }

    /** Вложенные блоки данного блока по порядку. */
    public List<DiagramNode> nestedIn(DiagramNode node) {
        return nodes.stream().filter(n -> n.outer() == node).toList();
    }
}
