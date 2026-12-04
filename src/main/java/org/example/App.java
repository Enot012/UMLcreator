package org.example;

import java.nio.file.Path;

/**
 * Точка входа CLI: собирает Java-исходники в UMLFri .frip2 диаграмму классов.
 */
public class App {

    /**
     * Запускает генерацию .frip2 файла.
     * Аргументы: {@code srcDir [outFile] [projectName] [compiledDir]}.
     *
     * @param args аргументы командной строки
     * @throws Exception при ошибке компиляции исходников, разбора или записи файла
     */
    public static void main(String[] args) throws Exception {
        String srcDir = args.length > 0 ? args[0] : "/home/enot012/University/US/Mammonths/src";
        String outFile = args.length > 1 ? args[1] : "Mams.frip2";
        String projectName = args.length > 2 ? args[2] : "Me";
        String compiledDir = args.length > 3 ? args[3] : null;

        Path out = Path.of(outFile).toAbsolutePath();
        UmlFriWriter uml = new UmlFriWriter(out, projectName);
        ProjectWalker.walk(srcDir, compiledDir, uml);
        System.out.println("Written: " + out);
    }
}
