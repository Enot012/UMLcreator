package org.example.constants;

/**
 * Сторона блока / направление движения на сетке трассировщика. Порядок важен: индекс ({@link #index()})
 * используется для арифметики по модулю 4 (поворот налево/направо, противоположная сторона).
 */
public enum Side {
    TOP(0, -1),
    RIGHT(1, 0),
    BOTTOM(0, 1),
    LEFT(-1, 0);

    private static final Side[] BY_INDEX = values();

    private final int dx;
    private final int dy;

    Side(int dx, int dy) {
        this.dx = dx;
        this.dy = dy;
    }

    /** Сдвиг по X на один шаг сетки при движении в эту сторону. */
    public int dx() {
        return dx;
    }

    /** Сдвиг по Y на один шаг сетки при движении в эту сторону. */
    public int dy() {
        return dy;
    }

    public int index() {
        return ordinal();
    }

    public Side opposite() {
        return of(index() + 2);
    }

    /** Сторона по индексу; индекс берётся по модулю 4, отрицательные допустимы. */
    public static Side of(int index) {
        return BY_INDEX[Math.floorMod(index, BY_INDEX.length)];
    }

    public boolean isHorizontal() {
        return this == LEFT || this == RIGHT;
    }
}
