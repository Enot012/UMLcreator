package org.example.constants;

/** Параметры силовой раскладки блоков и весов связей, влияющих на притяжение. */
public final class LayoutConstants {
    private LayoutConstants() {}

    /** Минимальный зазор между блоками: два поля маршрутизатора по 20 + дорожки для линий. */
    public static final int GAP = 70;
    /** Координата левого верхнего угла итоговой раскладки (отступ от края холста). */
    public static final int ORIGIN = 120;
    /** Шаг привязки координат блоков к сетке. */
    public static final int SNAP = 10;

    /** Число начальных расстановок для небольших диаграмм (из них выбирается лучшая). */
    public static final int TRIALS = 60;
    /** Число начальных расстановок для диаграмм из более чем {@link #LARGE_DIAGRAM} типов. */
    public static final int TRIALS_LARGE = 15;
    /** Порог размера диаграммы, после которого число расстановок уменьшается ради скорости. */
    public static final int LARGE_DIAGRAM = 40;

    /** Итераций силовой симуляции на одну расстановку. */
    public static final int ITERATIONS = 400;
    /** Максимум дополнительных проходов снятия наложений после симуляции. */
    public static final int SEPARATION_PASSES = 300;
    /** Максимум проходов «раздвижки» после привязки к сетке. */
    public static final int FIX_PASSES = 500;
    /** Максимум проходов сжатия к точке притяжения. */
    public static final int SQUEEZE_PASSES = 200;

    /** Желаемое отношение ширины к высоте (как в ручных диаграммах: чуть шире, чем выше). */
    public static final double TARGET_ASPECT = 1.3;
    /** Вес штрафа за отклонение от {@link #TARGET_ASPECT}. */
    public static final double ASPECT_WEIGHT = 15000.0;
    /** Во сколько раз гравитация к углу сильнее, чем к центру. */
    public static final double CORNER_GRAVITY = 3.0;
    /** Вес штрафа за удаление центра масс от выбранного угла (в долях габаритов). */
    public static final double ANCHOR_WEIGHT = 8000.0;

    /** Штраф оценки раскладки за пересечение двух линий связей. */
    public static final double CROSSING_PENALTY = 1000.0;
    /** Штраф оценки раскладки за линию, проходящую сквозь чужой блок. */
    public static final double THROUGH_PENALTY = 700.0;
    /** Делитель площади габаритов в оценке (чем меньше площадь — тем лучше). */
    public static final double AREA_DIVISOR = 8000.0;
    /** Делитель суммарной длины связей в оценке. */
    public static final double LENGTH_DIVISOR = 20.0;

    /** Множитель ширины ряда начальной расстановки для лучшей (первой) попытки. */
    public static final double ROW_FACTOR_BASE = 3.0;
    /** Начало диапазона случайного множителя ширины ряда в остальных попытках. */
    public static final double ROW_FACTOR_MIN = 2.0;
    /** Ширина диапазона случайного множителя ширины ряда. */
    public static final double ROW_FACTOR_SPREAD = 3.0;
    /** Множитель для детерминированных «зёрен» случайных расстановок. */
    public static final long SEED_MULTIPLIER = 7919L;
    /** Смещение «зёрен» случайных расстановок. */
    public static final long SEED_OFFSET = 13L;

    // ----- веса притяжения между блоками -----

    /** Вес наследования/реализации. */
    public static final int WEIGHT_HIERARCHY = 30;
    /** Вес композиции вложенного класса. */
    public static final int WEIGHT_COMPOSITION = 40;
    /** Вес ассоциации. */
    public static final int WEIGHT_ASSOCIATION = 12;
    /** Максимальный вес за упоминания имени класса в телах и сигнатурах (слабая связь без линии). */
    public static final int WEIGHT_MENTION_MAX = 6;
    /** Максимальный суммарный вес связи между двумя блоками. */
    public static final int WEIGHT_TOTAL_MAX = 40;
}
