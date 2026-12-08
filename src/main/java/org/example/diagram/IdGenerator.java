package org.example.diagram;

import java.util.UUID;

/** Источник идентификаторов элементов диаграммы. Подмена на детерминированный упрощает тесты и сравнение файлов. */
@FunctionalInterface
public interface IdGenerator {

    String next();

    /** Случайные UUID — формат идентификаторов umlfri2. */
    static IdGenerator uuid() {
        return () -> UUID.randomUUID().toString();
    }
}
