package org.example.output;

import org.example.diagram.ClassDiagram;

import java.io.IOException;
import java.nio.file.Path;

/** Сохраняет готовую диаграмму в файл определённого формата. */
public interface DiagramSerializer {

    /**
     * @param diagram     диаграмма с координатами и маршрутами
     * @param projectName имя проекта и диаграммы
     * @param target      файл результата; каталоги создаются при необходимости
     * @throws IOException при ошибке записи
     */
    void write(ClassDiagram diagram, String projectName, Path target) throws IOException;
}
