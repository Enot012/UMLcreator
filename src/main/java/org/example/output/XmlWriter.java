package org.example.output;

import java.util.ArrayDeque;
import java.util.Deque;

/** Минимальный построитель XML с отступами и экранированием значений атрибутов. */
final class XmlWriter {
    private static final String INDENT = "  ";

    private final StringBuilder sb = new StringBuilder("<?xml version='1.0' encoding='UTF-8'?>\n");
    private final Deque<String> open = new ArrayDeque<>();

    /** Открывающий тег; атрибуты передаются парами «имя, значение». */
    XmlWriter open(String tag, String... attrs) {
        line(tag, attrs, false);
        open.push(tag);
        return this;
    }

    /** Тег без содержимого. */
    XmlWriter empty(String tag, String... attrs) {
        line(tag, attrs, true);
        return this;
    }

    /** Закрывает последний открытый тег. */
    XmlWriter close() {
        String tag = open.pop();
        sb.append(INDENT.repeat(open.size())).append("</").append(tag).append(">\n");
        return this;
    }

    @Override
    public String toString() {
        if (!open.isEmpty()) throw new IllegalStateException("Не закрыт тег <" + open.peek() + ">");
        return sb.toString();
    }

    private void line(String tag, String[] attrs, boolean selfClosing) {
        if (attrs.length % 2 != 0) throw new IllegalArgumentException("Атрибуты — пары имя/значение");
        sb.append(INDENT.repeat(open.size())).append('<').append(tag);
        for (int i = 0; i < attrs.length; i += 2) {
            sb.append(' ').append(attrs[i]).append("=\"").append(escape(attrs[i + 1])).append('"');
        }
        sb.append(selfClosing ? "/>\n" : ">\n");
    }

    static String escape(String s) {
        if (s == null) return "";
        StringBuilder out = new StringBuilder(s.length() + 16);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '&' -> out.append("&amp;");
                case '<' -> out.append("&lt;");
                case '>' -> out.append("&gt;");
                case '"' -> out.append("&quot;");
                case '\'' -> out.append("&apos;");
                case '\n' -> out.append("&#10;");
                case '\r' -> { }
                case '\t' -> out.append("&#9;");
                default -> out.append(c < 0x20 ? ' ' : c);
            }
        }
        return out.toString();
    }
}
