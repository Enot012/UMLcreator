package org.example.constants;

/** Вид объявленного Java-типа. */
public enum TypeKind {
    CLASS("class"),
    INTERFACE("interface"),
    ENUM("enum"),
    RECORD("record");

    private final String keyword;

    TypeKind(String keyword) {
        this.keyword = keyword;
    }

    /** Ключевое слово Java; оно же используется как стереотип на диаграмме. */
    public String keyword() {
        return keyword;
    }
}
