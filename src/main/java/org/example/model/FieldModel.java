package org.example.model;

import org.example.constants.Modifier;

import java.util.Set;

/**
 * Поле класса.
 *
 * @param name      имя поля
 * @param type      тип в записи исходника, например {@code "Map<String, Object>"}
 * @param modifiers значимые модификаторы
 */
public record FieldModel(String name, String type, Set<Modifier> modifiers) {
    public FieldModel {
        modifiers = Set.copyOf(modifiers);
    }
}
