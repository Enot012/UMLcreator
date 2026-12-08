package org.example.diagram;

import org.example.geometry.Size;
import org.example.model.TypeModel;

/** Оценивает размер блока по его содержимому. */
public interface NodeSizer {

    /** Размер блока; ширина и высота кратны шагу сетки блоков. */
    Size sizeOf(TypeModel type);
}
