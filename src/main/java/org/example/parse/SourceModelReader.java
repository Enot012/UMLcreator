package org.example.parse;

import org.example.model.ProjectModel;

import java.nio.file.Path;

/**
 * Читает исходники проекта в языково-независимую {@link ProjectModel}.
 * Реализации для других языков или источников подключаются без изменения остального кода.
 */
public interface SourceModelReader {

    /**
     * @param sourceDir каталог исходников
     * @return модель всех найденных типов
     * @throws Exception при ошибке чтения или разбора
     */
    ProjectModel read(Path sourceDir) throws Exception;
}
