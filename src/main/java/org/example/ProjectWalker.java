package org.example;

import com.github.javaparser.ast.CompilationUnit;
import com.github.javaparser.ast.body.ClassOrInterfaceDeclaration;
import com.github.javaparser.ast.body.ConstructorDeclaration;
import com.github.javaparser.ast.body.EnumDeclaration;
import com.github.javaparser.ast.body.FieldDeclaration;
import com.github.javaparser.ast.body.MethodDeclaration;
import com.github.javaparser.ast.body.Parameter;
import com.github.javaparser.ast.Node;
import com.github.javaparser.ast.body.RecordDeclaration;
import com.github.javaparser.ast.expr.NameExpr;
import com.github.javaparser.ast.type.ClassOrInterfaceType;
import java.util.ArrayList;
import com.github.javaparser.ast.visitor.VoidVisitorAdapter;
import com.github.javaparser.utils.SourceRoot;

import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileObject;
import javax.tools.StandardJavaFileManager;
import javax.tools.ToolProvider;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/**
 * Обходит Java-исходники с помощью JavaParser и передаёт события в {@link ModelListener}.
 * Перед разбором проверяет наличие скомпилированных классов или компилирует исходники.
 */
public class ProjectWalker extends VoidVisitorAdapter<ModelListener> {

    /**
     * Разбирает исходники в каталоге: компилирует при необходимости, затем парсит и вызывает {@code out.finish()}.
     *
     * @param srcDir каталог с Java-исходниками
     * @param out    слушатель событий модели
     * @throws Exception при ошибке компиляции, чтения или парсинга
     */
    public static void walk(String srcDir, ModelListener out) throws Exception {
        walk(srcDir, null, out);
    }

    /**
     * Разбирает исходники в каталоге с опциональной папкой скомпилированных классов.
     *
     * @param srcDir      каталог с Java-исходниками
     * @param compiledDir каталог с уже скомпилированными .class; если null/пустой или классов нет,
     *                    исходники компилируются в {@code compiledDir} или во временную директорию
     * @param out         слушатель событий модели
     * @throws Exception при ошибке компиляции, чтения или парсинга
     */
    public static void walk(String srcDir, String compiledDir, ModelListener out) throws Exception {
        Path srcPath = Paths.get(srcDir);
        Path compiledPath = compiledDir == null || compiledDir.isBlank() ? null : Paths.get(compiledDir);

        if (compiledPath != null && hasClassFiles(compiledPath)) {
            System.out.println("Using existing compiled classes: " + compiledPath.toAbsolutePath());
        } else {
            compileSourceDir(srcPath, compiledPath);
        }

        SourceRoot root = new SourceRoot(srcPath);
        ProjectWalker walker = new ProjectWalker();
        for (var r : root.tryToParse()) {
            r.getResult().ifPresent(cu -> cu.accept(walker, out));
        }
        out.finish();
    }

    /**
     * Проверяет, есть ли в каталоге хотя бы один .class файл.
     *
     * @param dir каталог для проверки
     * @return {@code true}, если каталог существует и содержит .class файлы
     */
    private static boolean hasClassFiles(Path dir) {
        if (!Files.isDirectory(dir)) return false;
        try (Stream<Path> stream = Files.walk(dir)) {
            return stream.anyMatch(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(".class"));
        } catch (IOException e) {
            return false;
        }
    }

    /**
     * Компилирует все .java файлы из srcDir системным JavaCompiler.
     * Если compiledDir задан, .class записываются туда; иначе — во временную директорию, которая удаляется.
     *
     * @param srcDir      каталог исходников
     * @param compiledDir каталог вывода .class или {@code null} для временного каталога
     * @throws Exception при отсутствии JDK-компилятора или ошибке компиляции
     */
    private static void compileSourceDir(Path srcDir, Path compiledDir) throws Exception {
        if (!Files.isDirectory(srcDir)) {
            throw new IllegalArgumentException("Source directory does not exist: " + srcDir);
        }

        List<Path> javaFiles;
        try (Stream<Path> stream = Files.walk(srcDir)) {
            javaFiles = stream
                    .filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(".java"))
                    .sorted()
                    .toList();
        }

        if (javaFiles.isEmpty()) {
            return;
        }

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException(
                    "JavaCompiler недоступен. Запускайте приложение на JDK, а не на JRE.");
        }

        boolean tempOutput = compiledDir == null;
        Path outputDir = tempOutput ? Files.createTempDirectory("umlfri-javac-") : compiledDir;
        if (!tempOutput) {
            Files.createDirectories(outputDir);
        }

        try {
            DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
            try (StandardJavaFileManager fileManager =
                         compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
                Iterable<? extends JavaFileObject> units =
                        fileManager.getJavaFileObjectsFromPaths(javaFiles);

                List<String> options = List.of(
                        "-d", outputDir.toString(),
                        "-sourcepath", srcDir.toString(),
                        "-encoding", "UTF-8",
                        "-proc:none",
                        "-Xlint:none"
                );

                JavaCompiler.CompilationTask task =
                        compiler.getTask(null, fileManager, diagnostics, options, null, units);

                boolean ok = Boolean.TRUE.equals(task.call());
                if (!ok) {
                    StringBuilder sb = new StringBuilder();
                    sb.append("Компиляция исходников не удалась: ").append(srcDir).append('\n');
                    for (Diagnostic<?> d : diagnostics.getDiagnostics()) {
                        if (d.getKind() == Diagnostic.Kind.ERROR) {
                            sb.append(d).append('\n');
                        }
                    }
                    throw new IllegalStateException(sb.toString());
                }
            }
            if (!tempOutput) {
                System.out.println("Compiled classes: " + outputDir.toAbsolutePath());
            }
        } finally {
            if (tempOutput) {
                deleteRecursively(outputDir);
            }
        }
    }

    /**
     * Рекурсивно удаляет каталог, игнорируя ошибки отдельных файлов.
     *
     * @param dir каталог для удаления
     * @throws IOException при ошибке обхода каталога
     */
    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> stream = Files.walk(dir)) {
            stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // best-effort cleanup for temporary compiler output
                }
            });
        }
    }

    /**
     * Обрабатывает compilation unit: передаёт пакет, обходит типы и закрывает пакет.
     *
     * @param cu  узел JavaParser compilation unit
     * @param out слушатель модели
     */
    @Override
    public void visit(CompilationUnit cu, ModelListener out) {
        String pkg = cu.getPackageDeclaration()
                .map(p -> p.getNameAsString()).orElse("");
        out.startPackage(pkg);
        super.visit(cu, out);
        out.endPackage();
    }

    /**
     * Обрабатывает класс/интерфейс: передаёт метаданные типа, обходит члены и закрывает тип.
     *
     * @param c   объявление класса/интерфейса JavaParser
     * @param out слушатель модели
     */
    @Override
    public void visit(ClassOrInterfaceDeclaration c, ModelListener out) {
        out.startType(c.isInterface() ? "interface" : "class",
                c.getNameAsString(),
                c.getFullyQualifiedName().orElse(c.getNameAsString()),
                c.getExtendedTypes().stream().map(Object::toString).toList(),
                c.getImplementedTypes().stream().map(Object::toString).toList(),
                c.getAnnotations().stream().map(a -> a.getNameAsString()).toList(),
                c.getModifiers().stream().map(m -> m.getKeyword().asString()).toList());
        super.visit(c, out);
        out.references(referencedNames(c));
        out.endType();
    }

    /**
     * Обрабатывает enum: передаёт метаданные типа, обходит члены и закрывает тип.
     *
     * @param e   объявление enum JavaParser
     * @param out слушатель модели
     */
    @Override
    public void visit(EnumDeclaration e, ModelListener out) {
        out.startType("enum", e.getNameAsString(),
                e.getFullyQualifiedName().orElse(e.getNameAsString()),
                List.of(), e.getImplementedTypes().stream().map(Object::toString).toList(),
                e.getAnnotations().stream().map(a -> a.getNameAsString()).toList(),
                e.getModifiers().stream().map(m -> m.getKeyword().asString()).toList());
        super.visit(e, out);
        out.references(referencedNames(e));
        out.endType();
    }

    /**
     * Обрабатывает record: передаёт метаданные типа, компоненты record как поля (неявно private final),
     * обходит остальные члены и закрывает тип.
     *
     * @param r   объявление record JavaParser
     * @param out слушатель модели
     */
    @Override
    public void visit(RecordDeclaration r, ModelListener out) {
        out.startType("record", r.getNameAsString(),
                r.getFullyQualifiedName().orElse(r.getNameAsString()),
                List.of(), r.getImplementedTypes().stream().map(Object::toString).toList(),
                r.getAnnotations().stream().map(a -> a.getNameAsString()).toList(),
                r.getModifiers().stream().map(m -> m.getKeyword().asString()).toList());
        for (Parameter p : r.getParameters()) {
            out.field(p.getNameAsString(), p.getTypeAsString(), List.of("private", "final"));
        }
        super.visit(r, out);
        out.references(referencedNames(r));
        out.endType();
    }

    /**
     * Обрабатывает объявление поля; каждую переменную поля передаёт как отдельное поле модели.
     *
     * @param f   объявление поля JavaParser
     * @param out слушатель модели
     */
    @Override
    public void visit(FieldDeclaration f, ModelListener out) {
        f.getVariables().forEach(v -> out.field(
                v.getNameAsString(), v.getTypeAsString(),
                f.getModifiers().stream().map(m -> m.getKeyword().asString()).toList()));
    }

    /**
     * Обрабатывает объявление метода и передаёт его сигнатуру в модель.
     * Тело метода не обходится, чтобы не извлекать анонимные/локальные типы как члены класса.
     *
     * @param m   объявление метода JavaParser
     * @param out слушатель модели
     */
    @Override
    public void visit(MethodDeclaration m, ModelListener out) {
        out.method(m.getNameAsString(), m.getTypeAsString(),
                m.getParameters().stream()
                        .map(p -> new org.example.Param(p.getNameAsString(), p.getTypeAsString())).toList(),
                m.getModifiers().stream().map(x -> x.getKeyword().asString()).toList());
    }

    /**
     * Обрабатывает явно объявленный конструктор: передаётся как метод с именем класса,
     * а в качестве типа возврата — имя класса (как в UMLFri-диаграммах, нарисованных вручную).
     * Неявные конструкторы по умолчанию в исходниках отсутствуют и не выводятся.
     *
     * @param c   объявление конструктора JavaParser
     * @param out слушатель модели
     */
    @Override
    public void visit(ConstructorDeclaration c, ModelListener out) {
        out.method(c.getNameAsString(), c.getNameAsString(),
                c.getParameters().stream()
                        .map(p -> new org.example.Param(p.getNameAsString(), p.getTypeAsString())).toList(),
                c.getModifiers().stream().map(x -> x.getKeyword().asString()).toList());
    }

    /**
     * Собирает простые имена всех упомянутых типов и идентификаторов (в т.ч. {@code Util.call()}) в теле узла.
     *
     * @param n узел типа
     * @return имена с повторами
     */
    private static List<String> referencedNames(Node n) {
        List<String> r = new ArrayList<>();
        n.findAll(ClassOrInterfaceType.class).forEach(t -> r.add(t.getNameAsString()));
        n.findAll(NameExpr.class).forEach(x -> r.add(x.getNameAsString()));
        return r;
    }
}
