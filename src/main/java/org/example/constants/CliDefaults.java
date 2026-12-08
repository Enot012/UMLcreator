package org.example.constants;

/** Значения аргументов командной строки по умолчанию. */
public final class CliDefaults {
    private CliDefaults() {}

    /** Каталог исходников, если не указан. */
    public static final String SOURCE_DIR = "/home/enot012/University/INF/SEM/TCP/src";
    /** Выходной файл диаграммы. */
    public static final String OUTPUT_FILE = "tt.frip2";
    /** Имя проекта в диаграмме. */
    public static final String PROJECT_NAME = "Me";
    /** Вариант раскладки: 0 — лучший по оценке, больше — другой вид. */
    public static final int LAYOUT_VARIANT = 0;
    /** Маркер «аргумент не задан» для необязательного каталога скомпилированных классов. */
    public static final String SKIP_ARG = "-";
}
