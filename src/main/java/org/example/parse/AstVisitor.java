package org.example.parse;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.NodeList;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.expr.AnnotationExpr;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.nodeTypes.NodeWithAnnotations;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import com.github.javaparser.ast.visitor.VoidVisitorAdapter;
import org.example.constants.Modifier;
import org.example.constants.TypeKind;
import org.example.model.Param;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Обходит AST JavaParser и сообщает {@link ProjectModelBuilder} о пакетах, типах и их членах.
 * Тела методов не обходятся, чтобы локальные и анонимные типы не попадали в члены класса.
 */
final class AstVisitor extends VoidVisitorAdapter<ProjectModelBuilder> {

    @Override
    public void visit(CompilationUnit cu, ProjectModelBuilder out) {
        out.startPackage(cu.getPackageDeclaration().map(p -> p.getNameAsString()).orElse(""));
        super.visit(cu, out);
        out.endPackage();
    }

    @Override
    public void visit(ClassOrInterfaceDeclaration c, ProjectModelBuilder out) {
        out.startType(c.isInterface() ? TypeKind.INTERFACE : TypeKind.CLASS, c.getNameAsString(),
                c.getFullyQualifiedName().orElse(c.getNameAsString()),
                c.getExtendedTypes().stream().map(Object::toString).toList(),
                c.getImplementedTypes().stream().map(Object::toString).toList(),
                annotationNames(c), modifiers(c.getModifiers()));
        super.visit(c, out);
        out.references(referencedNames(c));
        out.endType();
    }

    @Override
    public void visit(EnumDeclaration e, ProjectModelBuilder out) {
        out.startType(TypeKind.ENUM, e.getNameAsString(), e.getFullyQualifiedName().orElse(e.getNameAsString()),
                List.of(), e.getImplementedTypes().stream().map(Object::toString).toList(),
                annotationNames(e), modifiers(e.getModifiers()));
        super.visit(e, out);
        out.references(referencedNames(e));
        out.endType();
    }

    @Override
    public void visit(RecordDeclaration r, ProjectModelBuilder out) {
        out.startType(TypeKind.RECORD, r.getNameAsString(), r.getFullyQualifiedName().orElse(r.getNameAsString()),
                List.of(), r.getImplementedTypes().stream().map(Object::toString).toList(),
                annotationNames(r), modifiers(r.getModifiers()));
        // компоненты record — неявно private final поля
        for (Parameter p : r.getParameters()) {
            out.field(p.getNameAsString(), p.getTypeAsString(), EnumSet.of(Modifier.PRIVATE, Modifier.FINAL));
        }
        super.visit(r, out);
        out.references(referencedNames(r));
        out.endType();
    }

    @Override
    public void visit(FieldDeclaration f, ProjectModelBuilder out) {
        Set<Modifier> mods = modifiers(f.getModifiers());
        f.getVariables().forEach(v -> out.field(v.getNameAsString(), v.getTypeAsString(), mods));
    }

    @Override
    public void visit(MethodDeclaration m, ProjectModelBuilder out) {
        out.method(m.getNameAsString(), m.getTypeAsString(), params(m.getParameters()),
                modifiers(m.getModifiers()), false);
    }

    /** Конструктор: имя класса и в качестве типа возврата (как в диаграммах, нарисованных вручную). */
    @Override
    public void visit(ConstructorDeclaration c, ProjectModelBuilder out) {
        out.method(c.getNameAsString(), c.getNameAsString(), params(c.getParameters()),
                modifiers(c.getModifiers()), true);
    }

    private static List<Param> params(NodeList<Parameter> parameters) {
        return parameters.stream().map(p -> new Param(p.getNameAsString(), p.getTypeAsString())).toList();
    }

    private static Set<Modifier> modifiers(NodeList<com.github.javaparser.ast.Modifier> modifiers) {
        Set<Modifier> result = Modifier.none();
        for (com.github.javaparser.ast.Modifier m : modifiers) {
            Modifier.fromKeyword(m.getKeyword().asString()).ifPresent(result::add);
        }
        return result;
    }

    private static List<String> annotationNames(NodeWithAnnotations<?> n) {
        return n.getAnnotations().stream().map(AnnotationExpr::getNameAsString).toList();
    }

    /** Простые имена всех упомянутых типов и идентификаторов (в т.ч. {@code Util.call()}) в теле узла. */
    private static List<String> referencedNames(Node n) {
        List<String> r = new ArrayList<>();
        n.findAll(ClassOrInterfaceType.class).forEach(t -> r.add(t.getNameAsString()));
        n.findAll(NameExpr.class).forEach(x -> r.add(x.getNameAsString()));
        return r;
    }
}
