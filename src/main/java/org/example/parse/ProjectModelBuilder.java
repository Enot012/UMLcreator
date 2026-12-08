package org.example.parse;

import org.example.constants.Modifier;
import org.example.constants.TypeKind;
import org.example.model.FieldModel;
import org.example.model.MethodModel;
import org.example.model.Param;
import org.example.model.ProjectModel;
import org.example.model.TypeModel;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Set;

/**
 * Накапливает события обхода AST и собирает {@link ProjectModel}. Не зависит от JavaParser,
 * поэтому подходит любому источнику, который умеет сообщать «начался тип / поле / метод / тип закончился».
 */
public final class ProjectModelBuilder {

    private final List<Pending> all = new ArrayList<>();
    private final Deque<Pending> open = new ArrayDeque<>();
    private String currentPackage = "";

    public void startPackage(String name) {
        currentPackage = name == null ? "" : name;
    }

    public void endPackage() {
        currentPackage = "";
    }

    public void startType(TypeKind kind, String name, String qualifiedName,
                          List<String> extendsTypes, List<String> implementsTypes,
                          List<String> annotations, Set<Modifier> modifiers) {
        String qn = qualifiedName == null || qualifiedName.isBlank() ? name : qualifiedName;
        Pending outer = open.peekLast();
        Pending t = new Pending(kind, name, qn, currentPackage, outer == null ? null : outer.qualifiedName,
                extendsTypes, implementsTypes, annotations, modifiers);
        all.add(t);
        open.addLast(t);
    }

    public void field(String name, String type, Set<Modifier> modifiers) {
        Pending t = open.peekLast();
        if (t != null) t.fields.add(new FieldModel(name, type, modifiers));
    }

    public void method(String name, String returnType, List<Param> params, Set<Modifier> modifiers,
                       boolean constructor) {
        Pending t = open.peekLast();
        if (t != null) t.methods.add(new MethodModel(name, returnType, params, modifiers, constructor));
    }

    public void references(List<String> names) {
        Pending t = open.peekLast();
        if (t != null && names != null) t.references.addAll(names);
    }

    public void endType() {
        if (!open.isEmpty()) open.removeLast();
    }

    public ProjectModel build() {
        return new ProjectModel(all.stream().map(Pending::toModel).toList());
    }

    /** Тип, который ещё может получать поля и методы. */
    private static final class Pending {
        final TypeKind kind;
        final String name, qualifiedName, packageName, outerName;
        final List<String> extendsTypes, implementsTypes, annotations;
        final Set<Modifier> modifiers;
        final List<FieldModel> fields = new ArrayList<>();
        final List<MethodModel> methods = new ArrayList<>();
        final List<String> references = new ArrayList<>();

        Pending(TypeKind kind, String name, String qualifiedName, String packageName, String outerName,
                List<String> extendsTypes, List<String> implementsTypes, List<String> annotations,
                Set<Modifier> modifiers) {
            this.kind = kind;
            this.name = name;
            this.qualifiedName = qualifiedName;
            this.packageName = packageName;
            this.outerName = outerName;
            this.extendsTypes = extendsTypes;
            this.implementsTypes = implementsTypes;
            this.annotations = annotations;
            this.modifiers = modifiers;
        }

        TypeModel toModel() {
            return new TypeModel(kind, name, qualifiedName, packageName, outerName, extendsTypes, implementsTypes,
                    annotations, modifiers, fields, methods, references);
        }
    }
}
