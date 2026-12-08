package org.example.model;

import org.example.constants.Modifier;

import java.util.List;
import java.util.Set;

/**
 * Метод или конструктор.
 *
 * @param name        имя метода (для конструктора — имя класса)
 * @param returnType  тип возврата; у конструктора — имя класса, как в диаграммах, нарисованных вручную
 * @param params      параметры по порядку
 * @param modifiers   значимые модификаторы
 * @param constructor {@code true} для конструктора
 */
public record MethodModel(String name, String returnType, List<Param> params,
                          Set<Modifier> modifiers, boolean constructor) {
    public MethodModel {
        params = List.copyOf(params);
        modifiers = Set.copyOf(modifiers);
    }

    /** Сигнатура для сопоставления перегрузок: имя и типы параметров без пробелов. */
    public String signature() {
        return name + "(" + String.join(",", params.stream().map(p -> p.type().replaceAll("\\s+", "")).toList()) + ")";
    }
}
