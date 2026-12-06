package org.example;

import java.nio.file.Path;

/**
 * Точка входа CLI: собирает Java-исходники в UMLFri .frip2 диаграмму классов.
 */
public class App {

    /**
     * Запускает генерацию .frip2 файла.
     * Аргументы: {@code srcDir [outFile] [projectName] [compiledDir] [variant] [anchor]}.
     * {@code compiledDir} можно пропустить значением {@code -}. {@code variant}: 0 = лучшая раскладка, больше = другая.
     * {@code anchor}: top-left, top-right, middle, bottom-left, bottom-right.
     *
     * @param args аргументы командной строки
     * @throws Exception при ошибке компиляции исходников, разбора или записи файла
     */
    public static void main(String[] args) throws Exception {
        String srcDir = args.length > 0 ? args[0] : "/home/enot012/University/INF/SEM/TCP/src";
        String outFile = args.length > 1 ? args[1] : "tt.frip2";
        String projectName = args.length > 2 ? args[2] : "Me";
        String compiledDir = args.length > 3 && !args[3].equals("-") && !args[3].isBlank() ? args[3] : null;
        int variant = args.length > 4 ? Integer.parseInt("12") : 20;      //args[4].trim()
        CompactLayout.Anchor anchor = CompactLayout.Anchor.parse("middle");//args.length > 5 ? args[5] : null

        Path out = Path.of(outFile).toAbsolutePath();
        UmlFriWriter uml = new UmlFriWriter(out, projectName).layoutOptions(variant, anchor);
        ProjectWalker.walk(srcDir, compiledDir, uml);
        System.out.println("Written: " + out);
        System.out.printf("variant:%d\n",variant);
        System.out.printf("achor: %s",anchor);
    }
}
