package org.example.diagram;

import org.example.constants.ConnectionType;
import org.example.model.ProjectModel;
import org.example.model.TypeModel;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Рабочее состояние сборки связей: блоки, уже найденные связи и поиск типов. Передаётся {@link RelationRule}. */
public final class RelationContext {
    private final ProjectModel project;
    private final IdGenerator ids;
    private final List<DiagramNode> nodes = new ArrayList<>();
    private final List<Relation> relations = new ArrayList<>();
    private final Map<TypeModel, DiagramNode> byType = new HashMap<>();

    RelationContext(ProjectModel project, IdGenerator ids) {
        this.project = project;
        this.ids = ids;
        for (TypeModel t : project.types()) {
            DiagramNode outer = t.outerName() == null ? null
                    : project.byQualifiedName(t.outerName()).map(byType::get).orElse(null);
            DiagramNode node = new DiagramNode(ids.next(), t, false, outer);
            nodes.add(node);
            byType.put(t, node);
        }
    }

    public ProjectModel project() { return project; }

    /** Снимок блоков на текущий момент; безопасен для обхода, пока правило добавляет новые. */
    public List<DiagramNode> nodes() { return List.copyOf(nodes); }

    /** Блок для типа проекта. */
    public DiagramNode nodeOf(TypeModel type) { return byType.get(type); }

    /** Создаёт блок библиотечного типа; в таблицу типов проекта он не попадает. Добавить его на диаграмму — {@link #addNodes}. */
    public DiagramNode newExternalNode(TypeModel type) {
        return new DiagramNode(ids.next(), type, true, null);
    }

    public void addNodes(List<DiagramNode> added) {
        nodes.addAll(added);
    }

    /** Создаёт связь {@code from → to} и регистрирует её в блоке-источнике. */
    public Relation addRelation(DiagramNode from, DiagramNode to, ConnectionType type) {
        Relation r = new Relation(ids.next(), type, from, to);
        from.outgoing().add(r);
        relations.add(r);
        return r;
    }

    /** Есть ли уже связь наследования/реализации/композиции между блоками (в любую сторону). */
    public boolean isStructurallyRelated(DiagramNode a, DiagramNode b) {
        for (Relation r : relations) {
            if (r.type() == ConnectionType.ASSOCIATION) continue;
            if ((r.source() == a && r.destination() == b) || (r.source() == b && r.destination() == a)) return true;
        }
        return false;
    }

    List<Relation> relations() { return relations; }

    ClassDiagram toDiagram() { return new ClassDiagram(nodes, relations); }
}
