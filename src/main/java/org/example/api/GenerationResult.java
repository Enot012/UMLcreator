package org.example.api;

import java.nio.file.Path;

/**
 * Итог генерации.
 *
 * @param file      созданный файл диаграммы
 * @param types     число блоков на диаграмме (с библиотечными)
 * @param relations число связей
 */
public record GenerationResult(Path file, int types, int relations) {}
