package org.example.model;

/**
 * Параметр метода.
 *
 * @param name имя параметра
 * @param type тип параметра в записи исходника, например {@code "String"}, {@code "List<Param>"}
 */
public record Param(String name, String type) {}
