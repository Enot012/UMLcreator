package org.example.constants;

import java.util.Locale;

/** Точка холста, к которой притягиваются блоки при раскладке. */
public enum Anchor {
    MIDDLE(0.5, 0.5),
    TOP_LEFT(0, 0),
    TOP_RIGHT(1, 0),
    BOTTOM_LEFT(0, 1),
    BOTTOM_RIGHT(1, 1);

    private final double fx;
    private final double fy;

    Anchor(double fx, double fy) {
        this.fx = fx;
        this.fy = fy;
    }

    /** Положение точки по X в долях ширины габаритов (0 — слева, 1 — справа). */
    public double fx() {
        return fx;
    }

    /** Положение точки по Y в долях высоты габаритов (0 — сверху, 1 — снизу). */
    public double fy() {
        return fy;
    }

    /** Разбирает "top-left", "top_right", "middle", "center", "bottom-right"...; пусто = middle. */
    public static Anchor parse(String s) {
        if (s == null || s.isBlank()) return MIDDLE;
        String k = s.trim().toLowerCase(Locale.ROOT).replace('_', '-').replace(' ', '-');
        return switch (k) {
            case "middle", "center", "centre" -> MIDDLE;
            case "top-left", "left-top" -> TOP_LEFT;
            case "top-right", "right-top" -> TOP_RIGHT;
            case "bottom-left", "left-bottom" -> BOTTOM_LEFT;
            case "bottom-right", "right-bottom" -> BOTTOM_RIGHT;
            default -> throw new IllegalArgumentException("Неизвестный центр притяжения: '" + s
                    + "'. Допустимо: top-left, top-right, middle, bottom-left, bottom-right");
        };
    }
}
