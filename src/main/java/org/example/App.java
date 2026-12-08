package org.example;

import org.example.api.GenerationResult;
import org.example.api.UmlGenerator;
import org.example.cli.GenerateArgs;

/**
 * Точка входа CLI: собирает Java-исходники в UMLFri .frip2 диаграмму классов.
 * Аргументы описаны в {@link GenerateArgs}.
 */
public final class App {
    private App() {}

    public static void main(String[] args) throws Exception {
        GenerateArgs a = GenerateArgs.parse(args);
        GenerationResult result = UmlGenerator.builder()
                .sourceDir(a.sourceDir())
                .output(a.output())
                .projectName(a.projectName())
                .compiledDir(a.compiledDir())
                .layout(a.variant(), a.anchor())
                .build()
                .generate();
        System.out.println("Written: " + result.file());
        System.out.printf("variant:%d\n", a.variant());
        System.out.printf("achor: %s", a.anchor());
    }
}
