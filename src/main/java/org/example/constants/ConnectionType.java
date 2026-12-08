package org.example.constants;

/** Тип связи между блоками; {@link #xmlName()} — идентификатор в метамодели umlfri2 (infjavauml). */
public enum ConnectionType {
    /** extends. */
    GENERALISATION("generalisation"),
    /** implements. */
    IMPLEMENTATION("implementation"),
    /** Вложенный класс → охватывающий. */
    COMPOSITION("composition"),
    /** Поле типа другого класса проекта. */
    ASSOCIATION("association");

    private final String xmlName;

    ConnectionType(String xmlName) {
        this.xmlName = xmlName;
    }

    public String xmlName() {
        return xmlName;
    }

    /** Наследование или реализация: связи иерархии, которые трассируются первыми и притягивают сильнее. */
    public boolean isHierarchy() {
        return this == GENERALISATION || this == IMPLEMENTATION;
    }

    public static ConnectionType fromXmlName(String name) {
        for (ConnectionType t : values()) {
            if (t.xmlName.equals(name)) return t;
        }
        throw new IllegalArgumentException("Неизвестный тип связи: " + name);
    }
}
