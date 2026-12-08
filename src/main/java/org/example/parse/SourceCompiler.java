package org.example.parse;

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
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Компилирует исходники системным {@link JavaCompiler}, чтобы не рисовать диаграмму по нерабочему коду. */
public final class SourceCompiler {

    private static final String CLASS_SUFFIX = ".class";
    private static final String JAVA_SUFFIX = ".java";
    private static final String TEMP_DIR_PREFIX = "umlfri-javac-";

    /**
     * Гарантирует, что исходники компилируются.
     *
     * @param srcDir      каталог исходников
     * @param compiledDir каталог для .class; если там уже есть классы — компиляция пропускается.
     *                    {@code null} — компилировать во временный каталог, который затем удаляется
     * @throws IllegalArgumentException если каталога исходников нет
     * @throws IllegalStateException    если нет JDK-компилятора или компиляция завершилась ошибкой
     */
    public void ensureCompiled(Path srcDir, Path compiledDir) throws IOException {
        if (compiledDir != null && hasClassFiles(compiledDir)) {
            System.out.println("Using existing compiled classes: " + compiledDir.toAbsolutePath());
            return;
        }
        compile(srcDir, compiledDir);
    }

    private static boolean hasClassFiles(Path dir) {
        if (!Files.isDirectory(dir)) return false;
        try (Stream<Path> stream = Files.walk(dir)) {
            return stream.anyMatch(p -> Files.isRegularFile(p) && p.getFileName().toString().endsWith(CLASS_SUFFIX));
        } catch (IOException e) {
            return false;
        }
    }

    private static void compile(Path srcDir, Path compiledDir) throws IOException {
        if (!Files.isDirectory(srcDir)) {
            throw new IllegalArgumentException("Source directory does not exist: " + srcDir);
        }
        List<Path> javaFiles = listJavaFiles(srcDir);
        if (javaFiles.isEmpty()) return;

        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            throw new IllegalStateException("JavaCompiler недоступен. Запускайте приложение на JDK, а не на JRE.");
        }

        boolean temporary = compiledDir == null;
        Path outputDir = temporary ? Files.createTempDirectory(TEMP_DIR_PREFIX) : compiledDir;
        Files.createDirectories(outputDir);
        try {
            runCompiler(compiler, srcDir, outputDir, javaFiles);
            if (!temporary) System.out.println("Compiled classes: " + outputDir.toAbsolutePath());
        } finally {
            if (temporary) deleteRecursively(outputDir);
        }
    }

    private static List<Path> listJavaFiles(Path srcDir) throws IOException {
        try (Stream<Path> stream = Files.walk(srcDir)) {
            return stream.filter(Files::isRegularFile)
                    .filter(p -> p.getFileName().toString().endsWith(JAVA_SUFFIX))
                    .sorted()
                    .toList();
        }
    }

    private static void runCompiler(JavaCompiler compiler, Path srcDir, Path outputDir, List<Path> javaFiles)
            throws IOException {
        DiagnosticCollector<JavaFileObject> diagnostics = new DiagnosticCollector<>();
        try (StandardJavaFileManager fileManager =
                     compiler.getStandardFileManager(diagnostics, null, StandardCharsets.UTF_8)) {
            List<String> options = List.of(
                    "-d", outputDir.toString(),
                    "-sourcepath", srcDir.toString(),
                    "-encoding", "UTF-8",
                    "-proc:none",
                    "-Xlint:none");
            var task = compiler.getTask(null, fileManager, diagnostics, options, null,
                    fileManager.getJavaFileObjectsFromPaths(javaFiles));
            if (!Boolean.TRUE.equals(task.call())) {
                StringBuilder sb = new StringBuilder("Компиляция исходников не удалась: ").append(srcDir).append('\n');
                for (Diagnostic<?> d : diagnostics.getDiagnostics()) {
                    if (d.getKind() == Diagnostic.Kind.ERROR) sb.append(d).append('\n');
                }
                throw new IllegalStateException(sb.toString());
            }
        }
    }

    /** Удаляет каталог, игнорируя ошибки отдельных файлов (очистка временного вывода компилятора). */
    private static void deleteRecursively(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> stream = Files.walk(dir)) {
            stream.sorted(Comparator.reverseOrder()).forEach(p -> {
                try {
                    Files.deleteIfExists(p);
                } catch (IOException ignored) {
                    // best-effort
                }
            });
        }
    }
}
