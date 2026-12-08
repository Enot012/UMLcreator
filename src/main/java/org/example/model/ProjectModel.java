package org.example.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Все типы разобранного проекта и поиск по имени. Типы идут в порядке объявления, внешние перед вложенными.
 */
public final class ProjectModel {
    private final List<TypeModel> types;
    private final Map<String, TypeModel> byQualifiedName = new LinkedHashMap<>();
    private final Map<String, List<TypeModel>> bySimpleName = new LinkedHashMap<>();

    public ProjectModel(List<TypeModel> types) {
        this.types = List.copyOf(types);
        for (TypeModel t : this.types) {
            byQualifiedName.put(t.qualifiedName(), t);
            bySimpleName.computeIfAbsent(t.name(), k -> new ArrayList<>()).add(t);
        }
    }

    public List<TypeModel> types() {
        return types;
    }

    public Optional<TypeModel> byQualifiedName(String qualifiedName) {
        return Optional.ofNullable(byQualifiedName.get(qualifiedName));
    }

    /** Есть ли в проекте хотя бы один тип с таким простым именем. */
    public boolean hasSimpleName(String simpleName) {
        return bySimpleName.containsKey(simpleName);
    }

    /** Тип по простому имени, если он в проекте единственный; при неоднозначности — пусто. */
    public Optional<TypeModel> uniqueBySimpleName(String simpleName) {
        List<TypeModel> candidates = bySimpleName.get(simpleName);
        return candidates != null && candidates.size() == 1 ? Optional.of(candidates.get(0)) : Optional.empty();
    }

    /**
     * Находит тип проекта по записи из extends/implements: сначала по полному имени, затем по простому,
     * если оно однозначно. Библиотечные и неоднозначные ссылки дают пусто.
     */
    public Optional<TypeModel> resolve(String typeRef) {
        if (typeRef == null || typeRef.isBlank()) return Optional.empty();
        String bare = TypeRefs.withoutGenerics(typeRef);
        TypeModel byFqn = byQualifiedName.get(bare);
        if (byFqn != null) return Optional.of(byFqn);
        return uniqueBySimpleName(TypeRefs.simpleName(bare));
    }

    /** Типы проекта, упомянутые в записи типа (с учётом дженериков и массивов), без повторов. */
    public List<TypeModel> referencedTypes(String type) {
        List<TypeModel> result = new ArrayList<>();
        for (String id : TypeRefs.identifiers(type)) {
            uniqueBySimpleName(id).filter(t -> !result.contains(t)).ifPresent(result::add);
        }
        return result;
    }
}
