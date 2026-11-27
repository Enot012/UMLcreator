package org.example;

/**
 * Параметр метода, полученный из AST JavaParser.
 *
 * @param name имя параметра, как возвращает {@code Parameter.getNameAsString()}
 * @param type тип параметра, как возвращает {@code Parameter.getTypeAsString()},
 *             например {@code "String"}, {@code "List<Param>"}
 */
public record Param(String name, String type) {}
