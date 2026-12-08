package org.example.api;

import org.example.check.DiagramVerifier;
import org.example.parse.SourceModelReader;

import java.nio.file.Path;
import java.util.List;

/** Проверка полноты диаграммы относительно исходников. */
public final class UmlVerifier {
    private final DiagramVerifier verifier;

    /** Проверка с компиляцией исходников; {@code compiledDir} может быть {@code null}. */
    public UmlVerifier(Path compiledDir) {
        this(SourceReaders.javaCompiled(compiledDir));
    }

    public UmlVerifier(SourceModelReader reader) {
        this.verifier = new DiagramVerifier(reader);
    }

    /**
     * @return расхождения между исходниками и диаграммой; пусто — всё сходится
     * @throws Exception при ошибке компиляции/разбора исходников или чтения диаграммы
     */
    public List<String> verify(Path sourceDir, Path diagram) throws Exception {
        return verifier.verify(sourceDir, diagram);
    }
}
