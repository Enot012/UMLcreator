package org.example.constants;

import java.util.Optional;
import java.util.Set;

/** Видимость члена класса и её UML-символ. */
public enum Visibility {
    PRIVATE("-"),
    PROTECTED("#"),
    PUBLIC("+"),
    /** Package-private; в Java явного ключевого слова нет. */
    PACKAGE("~");

    private final String symbol;

    Visibility(String symbol) {
        this.symbol = symbol;
    }

    /** UML-символ видимости: {@code -}, {@code #}, {@code +}, {@code ~}. */
    public String symbol() {
        return symbol;
    }

    /** Видимость, явно заданная модификаторами; пусто, если ни одного из private/protected/public нет. */
    public static Optional<Visibility> explicit(Set<Modifier> modifiers) {
        if (modifiers.contains(Modifier.PRIVATE)) return Optional.of(PRIVATE);
        if (modifiers.contains(Modifier.PROTECTED)) return Optional.of(PROTECTED);
        if (modifiers.contains(Modifier.PUBLIC)) return Optional.of(PUBLIC);
        return Optional.empty();
    }

    /** Эффективная видимость: явная, а если её нет — package-private. */
    public static Visibility of(Set<Modifier> modifiers) {
        return explicit(modifiers).orElse(PACKAGE);
    }

    /** Разбирает символ (из .frip2) обратно в видимость. */
    public static Optional<Visibility> fromSymbol(String symbol) {
        for (Visibility v : values()) {
            if (v.symbol.equals(symbol)) return Optional.of(v);
        }
        return Optional.empty();
    }
}
