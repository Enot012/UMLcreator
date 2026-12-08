package org.example.diagram;

import org.example.geometry.Size;
import org.example.model.FieldModel;
import org.example.model.MethodModel;
import org.example.model.TypeModel;

import java.util.ArrayList;
import java.util.List;

import static org.example.constants.SizingConstants.*;

/**
 * Грубая оценка размера блока по тексту (имя / стереотип / атрибуты / операции) с запасом.
 * umlfri2 измеряет текст настоящими метриками шрифта и доращивает блок, если сохранённый размер мал,
 * поэтому здесь достаточно не промахнуться в меньшую сторону, а не совпасть пиксель-в-пиксель.
 */
public final class TextNodeSizer implements NodeSizer {

    @Override
    public Size sizeOf(TypeModel t) {
        String stereotype = ClassNotation.stereotype(t);
        List<String> lines = new ArrayList<>();
        lines.add(t.name());
        if (!stereotype.isEmpty()) lines.add("«" + stereotype + "»");
        for (FieldModel f : t.fields()) lines.add(ClassNotation.fieldLine(f));
        for (MethodModel m : t.methods()) lines.add(ClassNotation.methodLine(m));

        int maxLen = lines.stream().mapToInt(String::length).max().orElse(10);
        int width = Math.max(MIN_W, (int) Math.ceil(maxLen * CHAR_PX) + SAFETY * 2);

        int height = LINE_H + SECTION_PAD;
        if (!stereotype.isEmpty()) height += LINE_H;
        if (!t.fields().isEmpty()) height += DIVIDER_H + SECTION_PAD + t.fields().size() * LINE_H;
        if (!t.methods().isEmpty()) height += DIVIDER_H + SECTION_PAD + t.methods().size() * LINE_H;
        height = Math.max(MIN_H, height + SAFETY);

        return new Size(roundUp(width), roundUp(height));
    }

    private static int roundUp(int v) {
        return (v + BLOCK_GRID - 1) / BLOCK_GRID * BLOCK_GRID;
    }
}
