package org.example.routing;

import org.example.geometry.Link;
import org.example.geometry.Point;
import org.example.geometry.Rect;

import java.util.List;

/** Прокладывает линии связей между размещёнными блоками. */
public interface EdgeRouter {

    /**
     * @param boxes    блоки; координаты, размеры и центры кратны шагу сетки
     * @param links    связи по индексам блоков
     * @param priority для каждой связи: {@code true} — прокладывать раньше остальных (наследование)
     * @return для каждой связи промежуточные точки излома (без центров блоков); пустой список — прямая линия
     */
    List<List<Point>> route(List<Rect> boxes, List<Link> links, List<Boolean> priority);
}
