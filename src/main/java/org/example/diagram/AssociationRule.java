package org.example.diagram;

import org.example.constants.ConnectionType;
import org.example.constants.Direction;
import org.example.constants.FriFormat;
import org.example.constants.ModelConstants;
import org.example.model.FieldModel;
import org.example.model.TypeModel;
import org.example.model.TypeRefs;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Ассоциации «класс → класс проекта» только по полям: класс владеет полем типа другого класса, в том числе
 * {@code List<X>} и массивом — тогда на конце кратность «*». Типы лишь в параметрах и возвращаемых значениях
 * методов связей не создают. Одна связь на пару; если связь есть в обе стороны — одна двусторонняя.
 * Пары, уже связанные наследованием или вложенностью, пропускаются.
 */
public final class AssociationRule implements RelationRule {

    @Override
    public void apply(RelationContext ctx) {
        Map<String, Relation> byPair = new HashMap<>();
        for (DiagramNode node : ctx.nodes()) {
            if (node.isExternal()) continue;
            for (Map.Entry<DiagramNode, Boolean> en : fieldTargets(ctx, node).entrySet()) {
                DiagramNode target = en.getKey();
                if (ctx.isStructurallyRelated(node, target)) continue;
                Relation reverse = byPair.get(target.id() + ">" + node.id());
                if (reverse != null) {
                    reverse.setDirection(Direction.BIDIRECTIONAL);
                    continue;
                }
                Relation r = ctx.addRelation(node, target, ConnectionType.ASSOCIATION);
                if (en.getValue()) r.setDestinationCardinality(FriFormat.CARDINALITY_MANY);
                byPair.put(node.id() + ">" + target.id(), r);
            }
        }
    }

    /** Блоки, на которые ссылаются поля типа, и признак «коллекция/массив» (хотя бы по одному полю). */
    private static Map<DiagramNode, Boolean> fieldTargets(RelationContext ctx, DiagramNode node) {
        Map<DiagramNode, Boolean> many = new LinkedHashMap<>();
        for (FieldModel f : node.type().fields()) {
            for (TypeModel referenced : ctx.project().referencedTypes(f.type())) {
                DiagramNode target = ctx.nodeOf(referenced);
                if (target == node) continue;
                many.merge(target, isMany(f.type()), (a, b) -> a || b);
            }
        }
        return many;
    }

    private static boolean isMany(String type) {
        return type != null && (type.contains("[")
                || TypeRefs.identifiers(type).stream().anyMatch(ModelConstants.COLLECTION_TYPES::contains));
    }
}
