package org.example.check;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** Содержимое .frip2, прочитанное для сверки с исходниками: классы модели и id блоков, размещённых на диаграмме. */
final class DiagramSnapshot {

    /** Связь из элемента модели. */
    record Connection(String type, String toId) {}

    /** Операция (метод) с параметрами. */
    static final class Operation {
        final Map<String, String> attrs = new HashMap<>();
        final List<Map<String, String>> params = new ArrayList<>();

        String name() {
            return attrs.getOrDefault("name", "");
        }

        /** Имя и типы параметров без пробелов: так же строится {@code MethodModel.signature()}. */
        String signature() {
            return name() + "(" + String.join(",", params.stream()
                    .map(p -> p.getOrDefault("type", "").replaceAll("\\s+", "")).toList()) + ")";
        }
    }

    /** Элемент модели типа class. */
    static final class ClassElement {
        final String id;
        /** Полное имя: пакеты и охватывающие классы через точку. */
        final String key;
        final Map<String, String> attrs = new HashMap<>();
        final List<Map<String, String>> fields = new ArrayList<>();
        final List<Operation> operations = new ArrayList<>();
        final List<Connection> connections = new ArrayList<>();

        ClassElement(String id, String key) {
            this.id = id;
            this.key = key;
        }

        String attr(String name) {
            return attrs.getOrDefault(name, "");
        }
    }

    final Map<String, ClassElement> classes = new LinkedHashMap<>();
    final Set<String> placedIds;

    DiagramSnapshot(Set<String> placedIds) {
        this.placedIds = placedIds;
    }
}
