package org.example;

import java.util.List;

/**
 * Слушатель событий модели, извлечённой из Java-исходников.
 * Реализация получает события в порядке обхода AST и может строить
 * собственное представление (например, файл UMLFri .frip2).
 */
public interface ModelListener {

    /**
     * Вызывается при входе в compilation unit с пакетом.
     *
     * @param name имя пакета JavaParser, например {@code "org.example"}; пустая строка для default package
     */
    void startPackage(String name);

    /**
     * Вызывается при начале описания типа.
     *
     * @param kind            вид типа: {@code "class"}, {@code "interface"}, {@code "enum"} или {@code "record"}
     * @param name            простое имя типа
     * @param qualifiedName   полное имя типа, если доступно; иначе простое имя
     * @param extendsTypes    строки extends-типа из JavaParser {@code toString()}
     * @param implementsTypes строки implements-типа из JavaParser {@code toString()}
     * @param annotations     имена аннотаций из JavaParser {@code getNameAsString()}
     * @param modifiers       модификаторы самого типа, например {@code ["public","abstract"]}
     */
    void startType(String kind, String name, String qualifiedName,
                   List<String> extendsTypes, List<String> implementsTypes,
                   List<String> annotations, List<String> modifiers);

    /**
     * Вызывается для каждого поля/переменной поля текущего типа.
     *
     * @param name      имя поля
     * @param type      тип поля из JavaParser {@code getTypeAsString()}
     * @param modifiers модификаторы JavaParser, например {@code ["private", "static"]}
     */
    void field(String name, String type, List<String> modifiers);

    /**
     * Вызывается для каждого метода текущего типа.
     *
     * @param name       имя метода из JavaParser {@code getNameAsString()}
     * @param returnType тип возврата из JavaParser {@code getTypeAsString()}, например {@code "void"}
     * @param params     список параметров метода
     * @param modifiers  модификаторы JavaParser, например {@code ["public"]}
     */
    void method(String name, String returnType,
                List<Param> params, List<String> modifiers);

    /**
     * Вызывается перед {@link #endType()} со всеми простыми именами типов/идентификаторов, упомянутых
     * в теле текущего типа (с повторами — как вес зависимости). Используется для раскладки диаграммы.
     *
     * @param names простые имена, которые могут оказаться типами проекта
     */
    default void references(List<String> names) {
    }

    /**
     * Вызывается после обхода всех членов и вложенных типов текущего типа.
     */
    void endType();

    /**
     * Вызывается после обхода compilation unit текущего пакета.
     */
    void endPackage();

    /**
     * Завершает генерацию и освобождает/записывает ресурсы.
     */
    void finish();
}


