package org.example.api;

import org.example.parse.CompilingSourceReader;
import org.example.parse.JavaSourceReader;
import org.example.parse.SourceCompiler;
import org.example.parse.SourceModelReader;

import java.nio.file.Path;

/** Готовые читатели исходников. */
public final class SourceReaders {
    private SourceReaders() {}

    /** Только разбор .java файлов, без компиляции. */
    public static SourceModelReader javaParserOnly() {
        return new JavaSourceReader();
    }

    /**
     * Разбор с предварительной проверкой, что исходники компилируются.
     *
     * @param compiledDir каталог скомпилированных классов; {@code null} — временный
     */
    public static SourceModelReader javaCompiled(Path compiledDir) {
        return new CompilingSourceReader(new JavaSourceReader(), new SourceCompiler(), compiledDir);
    }
}
