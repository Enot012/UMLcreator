package org.example;

import org.example.api.UmlVerifier;
import org.example.cli.CheckArgs;

import java.util.List;

/**
 * Точка входа CLI: проверяет полноту UML-диаграммы (.frip2) относительно Java-исходников.
 * Аргументы описаны в {@link CheckArgs}. Код возврата: 0 — всё сходится, 1 — есть расхождения.
 */
public final class CheckApp {
    private CheckApp() {}

    public static void main(String[] args) throws Exception {
        CheckArgs a = CheckArgs.parse(args);
        List<String> problems = new UmlVerifier(a.compiledDir()).verify(a.sourceDir(), a.diagram());
        if (problems.isEmpty()) {
            System.out.println("OK: диаграмма " + a.diagram() + " полностью соответствует исходникам.");
            return;
        }
        System.out.println("Найдено расхождений: " + problems.size());
        problems.forEach(p -> System.out.println(" - " + p));
        System.exit(1);
    }
}
