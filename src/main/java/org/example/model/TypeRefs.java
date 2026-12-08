package org.example.model;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Разбор записи типа из исходника ({@code "Map<String, List<Foo>>"}, {@code "Foo[]"}). */
public final class TypeRefs {
    private TypeRefs() {}

    private static final Pattern IDENTIFIER = Pattern.compile("[A-Za-z_][A-Za-z0-9_]*");

    /** Все идентификаторы в записи типа, с повторами, по порядку. */
    public static List<String> identifiers(String type) {
        List<String> result = new ArrayList<>();
        if (type == null) return result;
        Matcher m = IDENTIFIER.matcher(type);
        while (m.find()) result.add(m.group());
        return result;
    }

    /** Запись типа без аргументов дженерика: {@code "Base<T>"} → {@code "Base"}. */
    public static String withoutGenerics(String typeRef) {
        String s = typeRef.contains("<") ? typeRef.substring(0, typeRef.indexOf('<')) : typeRef;
        return s.trim();
    }

    /** Простое имя из возможно квалифицированного: {@code "java.util.List"} → {@code "List"}. */
    public static String simpleName(String qualified) {
        return qualified.substring(qualified.lastIndexOf('.') + 1);
    }
}
