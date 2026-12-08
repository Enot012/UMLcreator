package org.example.constants;

/**
 * Оценка размера блока класса по его тексту. umlfri2 сам доращивает блок до содержимого, если
 * сохранённый размер меньше необходимого, поэтому достаточно не промахнуться в меньшую сторону.
 */
public final class SizingConstants {
    private SizingConstants() {}

    /** Средняя ширина одного символа в пикселях (с запасом). */
    public static final double CHAR_PX = 7.4;
    /** Высота одной строки текста в блоке. */
    public static final int LINE_H = 18;
    /** Вертикальный отступ секции (имя / атрибуты / операции). */
    public static final int SECTION_PAD = 10;
    /** Высота разделительной линии между секциями. */
    public static final int DIVIDER_H = 4;
    /** Минимальная ширина блока. */
    public static final int MIN_W = 160;
    /** Минимальная высота блока. */
    public static final int MIN_H = 70;
    /** Запас по каждой оси на случай расхождения метрик шрифта (по ширине — с каждой стороны). */
    public static final int SAFETY = 10;
    /** Размеры блоков округляются вверх до кратных этому числу — тогда центры лежат на сетке 10px. */
    public static final int BLOCK_GRID = 20;
}
