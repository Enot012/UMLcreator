package org.example.constants;

import java.util.EnumSet;
import java.util.Optional;
import java.util.Set;

/**
 * Модификаторы Java, значимые для диаграммы. Остальные ({@code synchronized}, {@code native}, ...)
 * на диаграмму не попадают и при разборе отбрасываются.
 */
public enum Modifier {
    PUBLIC("public"),
    PROTECTED("protected"),
    PRIVATE("private"),
    STATIC("static"),
    FINAL("final"),
    ABSTRACT("abstract");

    private final String keyword;

    Modifier(String keyword) {
        this.keyword = keyword;
    }

    public String keyword() {
        return keyword;
    }

    /** Ищет модификатор по ключевому слову JavaParser ({@code Modifier.Keyword.asString()}). */
    public static Optional<Modifier> fromKeyword(String keyword) {
        for (Modifier m : values()) {
            if (m.keyword.equals(keyword)) return Optional.of(m);
        }
        return Optional.empty();
    }

    /** Пустой изменяемый набор модификаторов. */
    public static Set<Modifier> none() {
        return EnumSet.noneOf(Modifier.class);
    }
}
