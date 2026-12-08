package org.example.diagram;

import org.example.layout.Attraction;
import org.example.model.FieldModel;
import org.example.model.MethodModel;
import org.example.model.Param;
import org.example.model.ProjectModel;
import org.example.model.TypeModel;
import org.example.model.TypeRefs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.example.constants.LayoutConstants.*;

/**
 * Решает, какие блоки должны оказаться рядом. Притяжение: наследование/реализация — сильное, композиция —
 * самое сильное, ассоциации — среднее, упоминания имён проекта в телах и сигнатурах — слабое (чтобы
 * связанные классы оказывались рядом, даже если линия между ними не рисуется).
 */
public final class AttractionPlanner {

    private record Pair(int lo, int hi) {}

    public List<Attraction> plan(ClassDiagram diagram, ProjectModel project) {
        Map<Pair, Integer> weights = new LinkedHashMap<>();
        for (Relation r : diagram.relations()) {
            add(weights, r.source().index(), r.destination().index(), relationWeight(r));
        }
        for (DiagramNode node : diagram.nodes()) {
            mentions(node, project).forEach((target, count) -> {
                DiagramNode targetNode = diagram.nodeOf(target);
                if (targetNode != null) add(weights, node.index(), targetNode.index(), Math.min(count, WEIGHT_MENTION_MAX));
            });
        }
        List<Attraction> result = new ArrayList<>();
        weights.forEach((p, w) -> result.add(new Attraction(p.lo(), p.hi(), Math.min(w, WEIGHT_TOTAL_MAX))));
        return result;
    }

    private static int relationWeight(Relation r) {
        if (r.type().isHierarchy()) return WEIGHT_HIERARCHY;
        return switch (r.type()) {
            case COMPOSITION -> WEIGHT_COMPOSITION;
            default -> WEIGHT_ASSOCIATION;
        };
    }

    /** Сколько раз тип {@code node} упоминает каждый другой тип проекта (имена в полях, сигнатурах и телах). */
    private static Map<TypeModel, Integer> mentions(DiagramNode node, ProjectModel project) {
        TypeModel t = node.type();
        List<String> names = new ArrayList<>(t.references());
        for (FieldModel f : t.fields()) names.addAll(TypeRefs.identifiers(f.type()));
        for (MethodModel m : t.methods()) {
            names.addAll(TypeRefs.identifiers(m.returnType()));
            for (Param p : m.params()) names.addAll(TypeRefs.identifiers(p.type()));
        }
        Map<TypeModel, Integer> counts = new LinkedHashMap<>();
        for (String name : names) {
            project.uniqueBySimpleName(name).filter(c -> c != t).ifPresent(c -> counts.merge(c, 1, Integer::sum));
        }
        return counts;
    }

    private static void add(Map<Pair, Integer> weights, int a, int b, int weight) {
        if (a == b) return;
        weights.merge(new Pair(Math.min(a, b), Math.max(a, b)), weight, Integer::sum);
    }
}
