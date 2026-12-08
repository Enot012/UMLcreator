package org.example.constants;

import java.util.Set;

/** Константы анализа исходников. */
public final class ModelConstants {
    private ModelConstants() {}

    /**
     * Простые имена коллекций: поле такого типа (или массив) даёт ассоциацию с кратностью «много».
     */
    public static final Set<String> COLLECTION_TYPES =
            Set.of("List", "Set", "Collection", "Map", "Queue", "Deque", "Iterable");

    /** Неявные модификаторы поля интерфейса (константа). */
    public static final Set<Modifier> INTERFACE_FIELD_IMPLICIT =
            java.util.EnumSet.of(Modifier.PUBLIC, Modifier.STATIC, Modifier.FINAL);
}
