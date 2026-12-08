package org.example.diagram;

import org.example.constants.ConnectionType;

/** Композиция для вложенных классов: от вложенного к охватывающему (ромб рисуется у внешнего класса). */
public final class NestingRule implements RelationRule {

    @Override
    public void apply(RelationContext ctx) {
        for (DiagramNode node : ctx.nodes()) {
            if (node.outer() == null || node.isExternal()) continue;
            ctx.addRelation(node, node.outer(), ConnectionType.COMPOSITION);
        }
    }
}
