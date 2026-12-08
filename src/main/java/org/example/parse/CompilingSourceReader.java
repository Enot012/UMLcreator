package org.example.parse;

import org.example.model.ProjectModel;

import java.nio.file.Path;

/** Декоратор: перед чтением убеждается, что исходники компилируются. */
public final class CompilingSourceReader implements SourceModelReader {
    private final SourceModelReader delegate;
    private final SourceCompiler compiler;
    private final Path compiledDir;

    /**
     * @param delegate    читатель, которому передаётся работа после успешной компиляции
     * @param compiler    компилятор
     * @param compiledDir каталог скомпилированных классов или {@code null} — временный
     */
    public CompilingSourceReader(SourceModelReader delegate, SourceCompiler compiler, Path compiledDir) {
        this.delegate = delegate;
        this.compiler = compiler;
        this.compiledDir = compiledDir;
    }

    @Override
    public ProjectModel read(Path sourceDir) throws Exception {
        compiler.ensureCompiled(sourceDir, compiledDir);
        return delegate.read(sourceDir);
    }
}
