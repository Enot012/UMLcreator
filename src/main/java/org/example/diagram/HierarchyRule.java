package org.example.diagram;

import org.example.constants.ConnectionType;
import org.example.constants.TypeKind;
import org.example.model.TypeModel;
import org.example.model.TypeRefs;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * extends/implements → generalisation/implementation там, где цель однозначно находится среди типов проекта.
 * Для библиотечных типов ({@code Thread}, {@code Runnable}) создаётся внешний блок — один на имя. Неоднозначные
 * простые имена остаются текстом в note.
 */
public final class HierarchyRule implements RelationRule {

    @Override
    public void apply(RelationContext ctx) {
        Map<String, DiagramNode> external = new LinkedHashMap<>();
        for (DiagramNode node : ctx.nodes()) {
            TypeModel type = node.type();
            for (String ref : type.extendsTypes()) {
                link(ctx, node, ref, TypeKind.CLASS, ConnectionType.GENERALISATION, external);
            }
            for (String ref : type.implementsTypes()) {
                link(ctx, node, ref, TypeKind.INTERFACE, ConnectionType.IMPLEMENTATION, external);
            }
        }
        ctx.addNodes(new ArrayList<>(external.values()));
    }

    private void link(RelationContext ctx, DiagramNode from, String ref, TypeKind externalKind,
                      ConnectionType connection, Map<String, DiagramNode> external) {
        DiagramNode target = ctx.project().resolve(ref).map(ctx::nodeOf).orElse(null);
        if (target == null) target = externalNode(ctx, ref, externalKind, external);
        if (target == null || target == from) return;
        ctx.addRelation(from, target, connection);
        from.resolvedRefs().add(ref);
    }

    /** Блок библиотечного типа; {@code null}, если имя совпадает с классом проекта (ссылка неоднозначна). */
    private DiagramNode externalNode(RelationContext ctx, String ref, TypeKind kind, Map<String, DiagramNode> external) {
        if (ref == null || ref.isBlank()) return null;
        String bare = TypeRefs.withoutGenerics(ref);
        String simple = TypeRefs.simpleName(bare);
        if (simple.isEmpty() || ctx.project().hasSimpleName(simple)) return null;
        return external.computeIfAbsent(simple,
                k -> ctx.newExternalNode(TypeModel.external(kind, simple, bare)));
    }
}
