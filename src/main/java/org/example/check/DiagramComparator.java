package org.example.check;

import org.example.constants.ConnectionType;
import org.example.constants.ModelConstants;
import org.example.constants.Modifier;
import org.example.constants.TypeKind;
import org.example.constants.Visibility;
import org.example.model.FieldModel;
import org.example.model.MethodModel;
import org.example.model.Param;
import org.example.model.ProjectModel;
import org.example.model.TypeModel;
import org.example.model.TypeRefs;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

import static org.example.constants.FriFormat.*;

/**
 * Сверяет модель исходников с содержимым диаграммы: все ли типы, поля, методы и конструкторы на месте,
 * совпадают ли типы, параметры, видимость, static/abstract/final и связи extends/implements.
 * Каждое расхождение — строка в списке.
 */
final class DiagramComparator {

    private final ProjectModel project;
    private final DiagramSnapshot diagram;
    private final List<String> problems = new ArrayList<>();

    private DiagramComparator(ProjectModel project, DiagramSnapshot diagram) {
        this.project = project;
        this.diagram = diagram;
    }

    static List<String> compare(ProjectModel project, DiagramSnapshot diagram) {
        DiagramComparator c = new DiagramComparator(project, diagram);
        c.compareAll();
        return c.problems;
    }

    private void compareAll() {
        Map<String, TypeModel> sourceTypes = new LinkedHashMap<>();
        project.types().forEach(t -> sourceTypes.put(t.qualifiedName(), t));

        for (TypeModel s : sourceTypes.values()) {
            DiagramSnapshot.ClassElement d = diagram.classes.get(s.qualifiedName());
            if (d == null) {
                problems.add("[" + s.qualifiedName() + "] класс отсутствует на диаграмме");
                continue;
            }
            if (!diagram.placedIds.contains(d.id)) {
                problems.add("[" + s.qualifiedName() + "] класс есть в модели, но не размещён на class_diagram");
            }
            compareType(s, d);
        }
        for (var entry : diagram.classes.entrySet()) {
            if (!sourceTypes.containsKey(entry.getKey()) && !isExternal(entry.getValue())) {
                problems.add("[" + entry.getKey() + "] класс есть на диаграмме, но отсутствует в исходниках");
            }
        }
    }

    private void compareType(TypeModel s, DiagramSnapshot.ClassElement d) {
        String w = s.qualifiedName();
        compareStereotype(s, d, w);

        boolean expectedAbstract = s.modifiers().contains(Modifier.ABSTRACT) || s.isInterface();
        boolean actualAbstract = isTrue(d.attr(ATTR_ABSTRACT));
        if (expectedAbstract && !actualAbstract) problems.add("[" + w + "] не отмечен как abstract");
        if (!expectedAbstract && actualAbstract) problems.add("[" + w + "] отмечен как abstract, но в исходниках это не так");

        if (s.outerName() != null) {
            DiagramSnapshot.ClassElement outer = diagram.classes.get(s.outerName());
            boolean ok = outer != null && hasConnection(d, ConnectionType.COMPOSITION, outer.id);
            if (!ok) problems.add("[" + w + "] нет связи composition с внешним классом " + s.outerName());
        }
        compareRelations(s, d, s.extendsTypes(), ConnectionType.GENERALISATION, "extends");
        compareRelations(s, d, s.implementsTypes(), ConnectionType.IMPLEMENTATION, "implements");
        compareFields(s, d);
        compareMethods(s, d);
    }

    private void compareStereotype(TypeModel s, DiagramSnapshot.ClassElement d, String w) {
        Set<String> expected = new TreeSet<>();
        if (s.kind() != TypeKind.CLASS) expected.add(s.kind().keyword());
        if (s.modifiers().contains(Modifier.FINAL)) expected.add(STEREOTYPE_FINAL);
        Set<String> actual = new TreeSet<>();
        for (String x : d.attr(ATTR_STEREOTYPE).split(",")) {
            if (!x.isBlank()) actual.add(x.trim());
        }
        for (String x : expected) if (!actual.contains(x)) problems.add("[" + w + "] не хватает стереотипа «" + x + "»");
        for (String x : actual) if (!expected.contains(x)) problems.add("[" + w + "] лишний стереотип «" + x + "»");
    }

    private void compareRelations(TypeModel s, DiagramSnapshot.ClassElement d, List<String> refs,
                                  ConnectionType type, String word) {
        String connection = type.xmlName();
        for (String ref : refs) {
            TypeModel target = project.resolve(ref).orElse(null);
            if (target != null) {
                DiagramSnapshot.ClassElement dt = diagram.classes.get(target.qualifiedName());
                boolean ok = dt != null && hasConnection(d, type, dt.id);
                if (!ok) problems.add("[" + s.qualifiedName() + "] нет связи " + connection + " (" + word + " " + ref + ")");
            } else {
                // библиотечный тип: отдельный блок на диаграмме и связь к нему (либо упоминание в note)
                DiagramSnapshot.ClassElement ext = diagram.classes.get(TypeRefs.simpleName(TypeRefs.withoutGenerics(ref)));
                boolean ok = ext != null && isExternal(ext) && hasConnection(d, type, ext.id);
                if (!ok && !d.attr(ATTR_NOTE).contains(ref)) {
                    problems.add("[" + s.qualifiedName() + "] нет блока и связи " + connection
                            + " для библиотечного типа «" + ref + "» (" + word + ")");
                }
            }
        }
    }

    private static boolean hasConnection(DiagramSnapshot.ClassElement from, ConnectionType type, String toId) {
        return from.connections.stream().anyMatch(c -> c.type().equals(type.xmlName()) && c.toId().equals(toId));
    }

    private static boolean isExternal(DiagramSnapshot.ClassElement d) {
        return d != null && d.attr(ATTR_NOTE).startsWith(NOTE_EXTERNAL);
    }

    // ----- поля -----

    private void compareFields(TypeModel s, DiagramSnapshot.ClassElement d) {
        Map<String, Map<String, String>> actual = new LinkedHashMap<>();
        for (Map<String, String> f : d.fields) actual.put(f.getOrDefault(ATTR_NAME, ""), f);
        for (FieldModel f : s.fields()) {
            String w = s.qualifiedName() + "." + f.name();
            Map<String, String> a = actual.remove(f.name());
            if (a == null) { problems.add("[" + w + "] поле отсутствует на диаграмме"); continue; }
            if (!norm(f.type()).equals(norm(a.get(ATTR_TYPE)))) {
                problems.add("[" + w + "] тип поля: в коде «" + f.type() + "», на диаграмме «" + nz(a.get(ATTR_TYPE)) + "»");
            }
            Set<Modifier> mods = s.isInterface() ? withAll(f.modifiers(), ModelConstants.INTERFACE_FIELD_IMPLICIT) : f.modifiers();
            // в метамодели у поля по умолчанию первое значение «-»
            compareVisibility(w, "видимость поля", mods, a.getOrDefault(ATTR_VISIBILITY, Visibility.PRIVATE.symbol()));
            compareFlags(w, mods, a, true);
        }
        for (String name : actual.keySet()) {
            problems.add("[" + s.qualifiedName() + "." + name + "] поле есть на диаграмме, но отсутствует в исходниках");
        }
    }

    // ----- методы -----

    private void compareMethods(TypeModel s, DiagramSnapshot.ClassElement d) {
        List<DiagramSnapshot.Operation> remaining = new ArrayList<>(d.operations);
        List<MethodModel> unmatched = new ArrayList<>();

        for (MethodModel m : s.methods()) {
            DiagramSnapshot.Operation hit = remaining.stream()
                    .filter(o -> o.signature().equals(m.signature())).findFirst().orElse(null);
            if (hit == null) {
                unmatched.add(m);
            } else {
                remaining.remove(hit);
                compareMethod(s, m, hit);
            }
        }

        // не нашлось по сигнатуре: если по имени пара 1:1 — это несовпадение параметров, иначе пропуск/лишнее
        for (MethodModel m : unmatched) {
            List<DiagramSnapshot.Operation> sameName = remaining.stream().filter(o -> o.name().equals(m.name())).toList();
            long sourceSameName = unmatched.stream().filter(x -> x.name().equals(m.name())).count();
            String w = s.qualifiedName() + "." + m.name();
            if (sameName.size() == 1 && sourceSameName == 1) {
                DiagramSnapshot.Operation o = sameName.get(0);
                remaining.remove(o);
                problems.add("[" + w + "] параметры: в коде (" + paramsText(m.params()) + "), на диаграмме ("
                        + String.join(", ", o.params.stream().map(p -> nz(p.get(ATTR_NAME)) + ": " + nz(p.get(ATTR_TYPE))).toList()) + ")");
                compareMethod(s, m, o);
            } else {
                problems.add("[" + s.qualifiedName() + "] " + (m.constructor() ? "конструктор " : "метод ")
                        + m.name() + "(" + paramsText(m.params()) + ") отсутствует на диаграмме");
            }
        }
        for (DiagramSnapshot.Operation o : remaining) {
            problems.add("[" + s.qualifiedName() + "] метод " + (o.name().isEmpty() ? "?" : o.name()) + "(" + String.join(", ",
                    o.params.stream().map(p -> nz(p.get(ATTR_TYPE))).toList()) + ") есть на диаграмме, но отсутствует в исходниках");
        }
    }

    private void compareMethod(TypeModel s, MethodModel m, DiagramSnapshot.Operation o) {
        String w = s.qualifiedName() + "." + m.signature();

        String actualReturn = o.attrs.get(ATTR_RETURN_TYPE);
        if (actualReturn == null || actualReturn.isBlank()) {
            problems.add("[" + w + "] не указан тип возврата (в коде «" + m.returnType() + "»)");
        } else if (!norm(actualReturn).equals(norm(m.returnType()))) {
            problems.add("[" + w + "] тип возврата: в коде «" + m.returnType() + "», на диаграмме «" + actualReturn + "»");
        }

        Set<Modifier> mods = s.isInterface() ? implicitInterfaceMethodModifiers(m.modifiers()) : m.modifiers();
        // в метамодели у операции по умолчанию «+»
        compareVisibility(w, "видимость", mods, o.attrs.getOrDefault(ATTR_VISIBILITY, Visibility.PUBLIC.symbol()));
        compareFlags(w, mods, o.attrs, !m.constructor());

        // имена параметров (типы уже совпали по сигнатуре)
        for (int i = 0; i < m.params().size() && i < o.params.size(); i++) {
            String expected = m.params().get(i).name();
            String actual = nz(o.params.get(i).get(ATTR_NAME));
            if (!expected.equals(actual)) {
                problems.add("[" + w + "] имя параметра №" + (i + 1) + ": в коде «" + expected + "», на диаграмме «" + actual + "»");
            }
        }
    }

    // ----- общие проверки -----

    private void compareVisibility(String where, String what, Set<Modifier> mods, String actualSymbol) {
        String expected = Visibility.of(mods).symbol();
        if (!expected.equals(actualSymbol)) {
            problems.add("[" + where + "] " + what + ": в коде «" + expected + "», на диаграмме «" + actualSymbol + "»");
        }
    }

    private void compareFlags(String w, Set<Modifier> mods, Map<String, String> actual, boolean checkAbstract) {
        compareFlag(w, "static", mods.contains(Modifier.STATIC), isTrue(actual.get(ATTR_STATIC)));
        boolean actualFinal = Arrays.stream(actual.getOrDefault(ATTR_STEREOTYPE, "").split(","))
                .anyMatch(x -> x.trim().equals(STEREOTYPE_FINAL));
        compareFlag(w, "final (стереотип)", mods.contains(Modifier.FINAL), actualFinal);
        if (checkAbstract) {
            boolean expectedAbstract = mods.contains(Modifier.ABSTRACT);
            boolean actualAbstract = isTrue(actual.get(ATTR_ABSTRACT));
            if (expectedAbstract && !actualAbstract) problems.add("[" + w + "] не отмечен как abstract");
            if (!expectedAbstract && actualAbstract) problems.add("[" + w + "] отмечен как abstract, но в исходниках это не так");
        }
    }

    private void compareFlag(String w, String what, boolean expected, boolean actual) {
        if (expected && !actual) problems.add("[" + w + "] не отмечен " + what);
        if (!expected && actual) problems.add("[" + w + "] лишняя отметка " + what);
    }

    // ----- вспомогательное -----

    /** Методы интерфейса без private неявно public. */
    private static Set<Modifier> implicitInterfaceMethodModifiers(Set<Modifier> mods) {
        Set<Modifier> r = EnumSet.noneOf(Modifier.class);
        r.addAll(mods);
        if (!r.contains(Modifier.PRIVATE) && !r.contains(Modifier.PUBLIC)) r.add(Modifier.PUBLIC);
        return r;
    }

    private static Set<Modifier> withAll(Set<Modifier> mods, Set<Modifier> extra) {
        Set<Modifier> r = EnumSet.noneOf(Modifier.class);
        r.addAll(mods);
        r.addAll(extra);
        return r;
    }

    private static String nz(String s) { return s == null ? "" : s; }
    private static boolean isTrue(String s) { return "true".equalsIgnoreCase(s); }
    private static String norm(String s) { return s == null ? "" : s.replaceAll("\\s+", ""); }
    private static String paramsText(List<Param> ps) {
        return String.join(", ", ps.stream().map(p -> p.name() + ": " + p.type()).toList());
    }
}
