package org.example.check;

import org.example.model.ProjectModel;
import org.example.parse.SourceModelReader;

import java.nio.file.Path;
import java.util.List;

/** Проверяет полноту .frip2-диаграммы относительно исходников. */
public final class DiagramVerifier {
    private final SourceModelReader reader;
    private final DiagramReader diagramReader = new DiagramReader();

    public DiagramVerifier(SourceModelReader reader) {
        this.reader = reader;
    }

    /**
     * @param sourceDir каталог исходников
     * @param diagram   файл .frip2
     * @return расхождения в человекочитаемом виде; пустой список, если диаграмма полностью соответствует исходникам
     * @throws Exception при ошибке компиляции/разбора исходников или чтения диаграммы
     */
    public List<String> verify(Path sourceDir, Path diagram) throws Exception {
        ProjectModel project = reader.read(sourceDir);
        return DiagramComparator.compare(project, diagramReader.read(diagram));
    }
}
