package org.example.parse;

import com.github.javaparser.utils.SourceRoot;
import org.example.model.ProjectModel;

import java.nio.file.Path;

/** Разбирает .java файлы каталога JavaParser'ом. */
public final class JavaSourceReader implements SourceModelReader {

    @Override
    public ProjectModel read(Path sourceDir) throws Exception {
        ProjectModelBuilder builder = new ProjectModelBuilder();
        AstVisitor visitor = new AstVisitor();
        for (var parsed : new SourceRoot(sourceDir).tryToParse()) {
            parsed.getResult().ifPresent(cu -> cu.accept(visitor, builder));
        }
        return builder.build();
    }
}
