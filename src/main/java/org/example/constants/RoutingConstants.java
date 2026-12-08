package org.example.constants;

/** Параметры ортогональной трассировки связей (стоимости в алгоритме Дейкстры и геометрия портов). */
public final class RoutingConstants {
    private RoutingConstants() {}

    /** Шаг сетки = расстояние между параллельными линиями. */
    public static final int STEP = 10;
    /** Ширина запретной зоны вокруг блока: линии идут рядом, но не пересекают блок. */
    public static final int MARGIN = 20;
    /** Расстояние между соседними портами на стороне блока. */
    public static final int PORT_STEP = 10;
    /** Число портов в каждую сторону от оси центра стороны. */
    public static final int MAX_PORTS = 5;
    /** Сколько раз каждая линия перепрокладывается с учётом остальных. */
    public static final int ROUNDS = 3;
    /** Запас сетки справа и снизу от самого дальнего блока. */
    public static final int GRID_PADDING = 200;

    /** Штраф за поворот линии. */
    public static final int TURN_COST = 40;
    /** Штраф за шаг по дорожке, занятой другой линией (только если строго проложить не удалось). */
    public static final int OVERLAP_COST = 60;
    /** Штраф за пересечение чужой линии. */
    public static final int CROSS_COST = 80;
    /** Штраф порта за каждый шаг смещения от оси центра стороны. */
    public static final int PORT_OFFSET_COST = 3;
    /** Штраф за использование стороны, противоположной предпочтительной. */
    public static final int SIDE_OPPOSITE_COST = 250;
    /** Штраф за использование боковой (перпендикулярной предпочтительной) стороны. */
    public static final int SIDE_ADJACENT_COST = 80;
}
