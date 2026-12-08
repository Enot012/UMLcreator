package org.example.api;

import org.example.constants.FriFormat;
import org.example.diagram.AttractionPlanner;
import org.example.diagram.ClassDiagram;
import org.example.diagram.DiagramAssembler;
import org.example.diagram.IdGenerator;
import org.example.diagram.NodeSizer;
import org.example.diagram.RelationRule;
import org.example.diagram.TextNodeSizer;
import org.example.layout.CompactLayout;
import org.example.layout.LayoutOptions;
import org.example.layout.LayoutStrategy;
import org.example.model.ProjectModel;
import org.example.output.DiagramSerializer;
import org.example.output.FriDiagramSerializer;
import org.example.parse.SourceModelReader;
import org.example.routing.EdgeRouter;
import org.example.routing.OrthoRouter;

import java.nio.file.Path;
import java.util.List;
import java.util.Objects;

/**
 * Точка входа в библиотеку: исходники → диаграмма классов UMLFri2.
 * <pre>{@code
 * GenerationResult r = UmlGenerator.builder()
 *         .sourceDir(Path.of("src"))
 *         .output(Path.of("diagram.frip2"))
 *         .layout(20, Anchor.MIDDLE)
 *         .build()
 *         .generate();
 * }</pre>
 * Каждый этап (чтение, правила связей, размеры, раскладка, трассировка, сохранение) можно заменить
 * своей реализацией через {@link Builder}; без замен работает конвейер по умолчанию.
 */
public final class UmlGenerator {
    private final Path sourceDir;
    private final Path output;
    private final String projectName;
    private final SourceModelReader reader;
    private final DiagramAssembler assembler;
    private final DiagramSerializer serializer;

    private UmlGenerator(Builder b) {
        this.sourceDir = b.sourceDir;
        this.output = b.output.toAbsolutePath();
        this.projectName = b.projectName != null ? b.projectName : defaultProjectName(this.output);
        IdGenerator ids = b.ids != null ? b.ids : IdGenerator.uuid();
        this.reader = b.reader != null ? b.reader : SourceReaders.javaCompiled(b.compiledDir);
        this.assembler = new DiagramAssembler(
                b.rules != null ? b.rules : DiagramAssembler.defaultRules(),
                b.sizer != null ? b.sizer : new TextNodeSizer(),
                new AttractionPlanner(),
                b.layout != null ? b.layout : new CompactLayout(b.layoutOptions),
                b.router != null ? b.router : new OrthoRouter(),
                ids);
        this.serializer = b.serializer != null ? b.serializer : new FriDiagramSerializer(ids);
    }

    public static Builder builder() {
        return new Builder();
    }

    /**
     * Читает исходники, строит и сохраняет диаграмму.
     *
     * @throws Exception при ошибке компиляции, разбора исходников или записи файла
     */
    public GenerationResult generate() throws Exception {
        ProjectModel project = reader.read(sourceDir);
        ClassDiagram diagram = assembler.assemble(project);
        serializer.write(diagram, projectName, output);
        return new GenerationResult(output, diagram.nodes().size(), diagram.relations().size());
    }

    private static String defaultProjectName(Path file) {
        String name = file.getFileName().toString();
        if (name.toLowerCase().endsWith(FriFormat.FILE_EXTENSION)) {
            name = name.substring(0, name.length() - FriFormat.FILE_EXTENSION.length());
        }
        return name.isEmpty() ? "Project" : name;
    }

    /** Настройка генератора. Обязательны только {@link #sourceDir} и {@link #output}. */
    public static final class Builder {
        private Path sourceDir;
        private Path output;
        private String projectName;
        private Path compiledDir;
        private LayoutOptions layoutOptions = LayoutOptions.defaults();
        private SourceModelReader reader;
        private List<RelationRule> rules;
        private NodeSizer sizer;
        private LayoutStrategy layout;
        private EdgeRouter router;
        private DiagramSerializer serializer;
        private IdGenerator ids;

        private Builder() {}

        /** Каталог с Java-исходниками. */
        public Builder sourceDir(Path sourceDir) { this.sourceDir = sourceDir; return this; }

        /** Файл результата. */
        public Builder output(Path output) { this.output = output; return this; }

        /** Имя проекта в диаграмме; по умолчанию — имя выходного файла без расширения. */
        public Builder projectName(String projectName) { this.projectName = projectName; return this; }

        /** Каталог скомпилированных классов; не задан — компиляция во временный каталог. Игнорируется при {@link #sourceReader}. */
        public Builder compiledDir(Path compiledDir) { this.compiledDir = compiledDir; return this; }

        /** Параметры стандартной раскладки: номер варианта (0 — лучший) и точка притяжения. Игнорируется при {@link #layoutStrategy}. */
        public Builder layout(int variant, org.example.constants.Anchor anchor) {
            this.layoutOptions = new LayoutOptions(variant, anchor);
            return this;
        }

        public Builder sourceReader(SourceModelReader reader) { this.reader = reader; return this; }
        public Builder relationRules(List<RelationRule> rules) { this.rules = rules; return this; }
        public Builder nodeSizer(NodeSizer sizer) { this.sizer = sizer; return this; }
        public Builder layoutStrategy(LayoutStrategy layout) { this.layout = layout; return this; }
        public Builder router(EdgeRouter router) { this.router = router; return this; }
        public Builder serializer(DiagramSerializer serializer) { this.serializer = serializer; return this; }

        /** Источник id элементов; для воспроизводимых файлов подставьте детерминированный. */
        public Builder idGenerator(IdGenerator ids) { this.ids = ids; return this; }

        public UmlGenerator build() {
            Objects.requireNonNull(sourceDir, "sourceDir");
            Objects.requireNonNull(output, "output");
            return new UmlGenerator(this);
        }
    }
}
