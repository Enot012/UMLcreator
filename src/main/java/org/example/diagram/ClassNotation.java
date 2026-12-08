package org.example.diagram;

import org.example.constants.FriFormat;
import org.example.constants.Modifier;
import org.example.constants.TypeKind;
import org.example.constants.Visibility;
import org.example.model.FieldModel;
import org.example.model.MethodModel;
import org.example.model.TypeModel;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Collectors;

/** Текстовое представление типа и его членов на диаграмме: стереотипы, строки атрибутов и операций, note. */
public final class ClassNotation {
    private ClassNotation() {}

    private static final String FINAL_MARK = "«" + FriFormat.STEREOTYPE_FINAL + "»  ";

    /** Стереотип блока: вид типа (кроме обычного класса) и {@code final}, через запятую; может быть пустым. */
    public static String stereotype(TypeModel t) {
        List<String> parts = new ArrayList<>();
        if (t.kind() != TypeKind.CLASS) parts.add(t.kind().keyword());
        if (t.modifiers().contains(Modifier.FINAL)) parts.add(FriFormat.STEREOTYPE_FINAL);
        return String.join(", ", parts);
    }

    /** Строка атрибута в том виде, в каком umlfri2 рисует её в блоке; по ней оценивается ширина. */
    public static String fieldLine(FieldModel f) {
        String type = notBlank(f.type()) ? ": " + f.type() : "";
        return visibilityPrefix(f.modifiers()) + finalMark(f.modifiers()) + f.name() + type;
    }

    /** Строка операции в том виде, в каком umlfri2 рисует её в блоке. */
    public static String methodLine(MethodModel m) {
        String params = m.params().stream()
                .map(p -> p.name() + (notBlank(p.type()) ? ": " + p.type() : ""))
                .collect(Collectors.joining(", "));
        String rtype = notBlank(m.returnType()) ? ": " + m.returnType() : "";
        return visibilityPrefix(m.modifiers()) + finalMark(m.modifiers()) + m.name() + "(" + params + ")" + rtype;
    }

    /** Заметка блока: признак библиотечного типа, полное имя, неразрешённые extends/implements, аннотации. */
    public static String note(DiagramNode node) {
        TypeModel t = node.type();
        List<String> parts = new ArrayList<>();
        if (node.isExternal()) parts.add(FriFormat.NOTE_EXTERNAL);
        if (t.qualifiedName() != null && !t.qualifiedName().equals(t.name())) {
            parts.add(FriFormat.NOTE_FQN_PREFIX + t.qualifiedName());
        }
        List<String> extUnresolved = t.extendsTypes().stream().filter(s -> !node.resolvedRefs().contains(s)).toList();
        List<String> implUnresolved = t.implementsTypes().stream().filter(s -> !node.resolvedRefs().contains(s)).toList();
        if (!extUnresolved.isEmpty()) parts.add(FriFormat.NOTE_EXTENDS_PREFIX + String.join(", ", extUnresolved));
        if (!implUnresolved.isEmpty()) parts.add(FriFormat.NOTE_IMPLEMENTS_PREFIX + String.join(", ", implUnresolved));
        if (!t.annotations().isEmpty()) parts.add(FriFormat.NOTE_ANNOTATIONS_PREFIX + String.join(", @", t.annotations()));
        return String.join("\n", parts);
    }

    private static String visibilityPrefix(java.util.Set<Modifier> modifiers) {
        return Visibility.explicit(modifiers).map(v -> v.symbol() + " ").orElse("");
    }

    private static String finalMark(java.util.Set<Modifier> modifiers) {
        return modifiers.contains(Modifier.FINAL) ? FINAL_MARK : "";
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }
}
