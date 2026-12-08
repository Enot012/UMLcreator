package org.example.geometry;

/** Прямоугольник блока на холсте: левый верхний угол и размер, пиксели. */
public record Rect(int x, int y, int width, int height) {
    public static Rect of(Point origin, Size size) {
        return new Rect(origin.x(), origin.y(), size.width(), size.height());
    }

    public int centerX() {
        return x + width / 2;
    }

    public int centerY() {
        return y + height / 2;
    }
}
