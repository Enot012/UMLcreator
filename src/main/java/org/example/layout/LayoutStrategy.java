package org.example.layout;

import org.example.geometry.Link;
import org.example.geometry.Point;
import org.example.geometry.Size;

import java.util.List;

/** Размещает блоки на холсте. Подменяемая стратегия: сетка, иерархия, силовая раскладка и т.д. */
public interface LayoutStrategy {

    /**
     * @param sizes       размеры блоков (кратны 20, чтобы центры лежали на сетке 10px)
     * @param attractions притяжения между блоками
     * @param drawn       линии, которые будут нарисованы: по ним оценивается число пересечений
     * @return левый верхний угол каждого блока, в порядке {@code sizes}
     */
    List<Point> place(List<Size> sizes, List<Attraction> attractions, List<Link> drawn);
}
