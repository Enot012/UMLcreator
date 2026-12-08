package org.example.model;

import org.example.constants.Modifier;
import org.example.constants.TypeKind;

import java.util.List;
import java.util.Set;

/**
 * Объявленный тип (класс, интерфейс, enum, record), в том числе вложенный.
 * Сравнивается по ссылке: два типа с одинаковым содержимым — всё равно разные объявления.
 *
 * @param kind            вид типа
 * @param name            простое имя
 * @param qualifiedName   полное имя (для вложенных — через внешний класс)
 * @param packageName     пакет, пустая строка для default package
 * @param outerName       полное имя охватывающего типа или {@code null} для типа верхнего уровня
 * @param extendsTypes    записи extends как в исходнике, например {@code "Base<T>"}
 * @param implementsTypes записи implements как в исходнике
 * @param annotations     простые имена аннотаций
 * @param modifiers       значимые модификаторы типа
 * @param fields          поля по порядку объявления
 * @param methods         методы и конструкторы по порядку объявления
 * @param references      простые имена всех типов и идентификаторов, упомянутых в теле (с повторами)
 */
public record TypeModel(TypeKind kind, String name, String qualifiedName, String packageName, String outerName,
                        List<String> extendsTypes, List<String> implementsTypes, List<String> annotations,
                        Set<Modifier> modifiers, List<FieldModel> fields, List<MethodModel> methods,
                        List<String> references) {

    public TypeModel {
        extendsTypes = List.copyOf(extendsTypes);
        implementsTypes = List.copyOf(implementsTypes);
        annotations = List.copyOf(annotations);
        modifiers = Set.copyOf(modifiers);
        fields = List.copyOf(fields);
        methods = List.copyOf(methods);
        references = List.copyOf(references);
    }

    public boolean isInterface() {
        return kind == TypeKind.INTERFACE;
    }

    public boolean isNested() {
        return outerName != null;
    }

    /** Тип-заглушка для библиотечного класса, на который ссылается extends/implements. */
    public static TypeModel external(TypeKind kind, String simpleName, String qualifiedName) {
        return new TypeModel(kind, simpleName, qualifiedName, "", null, List.of(), List.of(), List.of(),
                Set.of(), List.of(), List.of(), List.of());
    }

    @Override
    public boolean equals(Object o) {
        return this == o;
    }

    @Override
    public int hashCode() {
        return System.identityHashCode(this);
    }
}
