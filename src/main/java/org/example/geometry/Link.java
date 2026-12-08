package org.example.geometry;

/**
 * Связь между двумя блоками по индексам в общем списке блоков.
 *
 * @param from индекс источника
 * @param to   индекс назначения
 */
public record Link(int from, int to) {}
