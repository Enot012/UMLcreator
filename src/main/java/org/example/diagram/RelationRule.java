package org.example.diagram;

/**
 * Правило, добавляющее на диаграмму один вид связей. Новый вид связи — новая реализация,
 * существующий код не меняется.
 */
public interface RelationRule {

    void apply(RelationContext context);
}
