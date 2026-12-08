package org.example.diagram;

import org.example.geometry.Link;
import org.example.geometry.Point;
import org.example.geometry.Rect;
import org.example.geometry.Size;
import org.example.layout.LayoutStrategy;
import org.example.model.ProjectModel;
import org.example.routing.EdgeRouter;

import java.util.List;

/**
 * Собирает диаграмму классов из модели проекта: связи → размеры → раскладка → трассировка линий.
 * Каждый шаг — отдельная заменяемая зависимость.
 */
public final class DiagramAssembler {
    private final List<RelationRule> rules;
    private final NodeSizer sizer;
    private final AttractionPlanner planner;
    private final LayoutStrategy layout;
    private final EdgeRouter router;
    private final IdGenerator ids;

    /**
     * @param rules  правила связей; применяются по порядку (порядок влияет на результат: ассоциации
     *               пропускают пары, уже связанные наследованием или вложенностью)
     */
    public DiagramAssembler(List<RelationRule> rules, NodeSizer sizer, AttractionPlanner planner,
                            LayoutStrategy layout, EdgeRouter router, IdGenerator ids) {
        this.rules = List.copyOf(rules);
        this.sizer = sizer;
        this.planner = planner;
        this.layout = layout;
        this.router = router;
        this.ids = ids;
    }

    /** Набор правил по умолчанию: наследование/реализация, вложенность, ассоциации. */
    public static List<RelationRule> defaultRules() {
        return List.of(new HierarchyRule(), new NestingRule(), new AssociationRule());
    }

    public ClassDiagram assemble(ProjectModel project) {
        RelationContext ctx = new RelationContext(project, ids);
        rules.forEach(rule -> rule.apply(ctx));
        ClassDiagram diagram = ctx.toDiagram();

        place(diagram, project);
        route(diagram);
        return diagram;
    }

    private void place(ClassDiagram diagram, ProjectModel project) {
        List<DiagramNode> nodes = diagram.nodes();
        List<Size> sizes = nodes.stream().map(n -> sizer.sizeOf(n.type())).toList();
        List<Link> drawn = diagram.relations().stream()
                .map(r -> new Link(r.source().index(), r.destination().index())).toList();
        List<Point> origins = layout.place(sizes, planner.plan(diagram, project), drawn);
        for (int i = 0; i < nodes.size(); i++) {
            nodes.get(i).setBounds(Rect.of(origins.get(i), sizes.get(i)));
        }
    }

    private void route(ClassDiagram diagram) {
        List<Relation> relations = diagram.relations();
        List<Rect> boxes = diagram.nodes().stream().map(DiagramNode::bounds).toList();
        List<Link> links = relations.stream()
                .map(r -> new Link(r.source().index(), r.destination().index())).toList();
        List<Boolean> priority = relations.stream().map(r -> r.type().isHierarchy()).toList();
        List<List<Point>> routes = router.route(boxes, links, priority);
        for (int i = 0; i < relations.size(); i++) relations.get(i).setRoute(routes.get(i));
    }
}
