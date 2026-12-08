package org.example.constants;

/** Направление ассоциации (атрибут {@code direction} в метамодели). */
public enum Direction {
    /** Значение по умолчанию в метамодели — в файл не пишется. */
    TO_DESTINATION("toDestination"),
    BIDIRECTIONAL("bidirectional");

    private final String xmlName;

    Direction(String xmlName) {
        this.xmlName = xmlName;
    }

    public String xmlName() {
        return xmlName;
    }
}
