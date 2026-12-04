package org.example;

import java.nio.file.Path;
import java.util.List;

/**
 * Точка входа CLI: проверяет полноту UML-диаграммы (.frip2) относительно Java-исходников.
 * Аргументы: {@code srcDir diagramFile [compiledDir]}. Код возврата: 0 — всё сходится, 1 — есть расхождения.
 */
public class CheckApp {

    /**
     * Запускает проверку и печатает расхождения в консоль.
     *
     * @param args {@code srcDir diagramFile [compiledDir]}
     * @throws Exception при ошибке компиляции/разбора исходников или чтения диаграммы
     */
    public static void main(String[] args) throws Exception {
        String srcDir = args.length > 0 ? args[0] : "/home/enot012/University/US/Mammonths/src";
        String diagram = args.length > 1 ? args[1] : "Mammonts.frip2";
        String compiledDir = args.length > 2 ? args[2] : null;

        List<String> problems = DiagramChecker.check(srcDir, compiledDir, Path.of(diagram).toAbsolutePath());
        if (problems.isEmpty()) {
            System.out.println("OK: диаграмма " + diagram + " полностью соответствует исходникам.");
            return;
        }
        System.out.println("Найдено расхождений: " + problems.size());
        problems.forEach(p -> System.out.println(" - " + p));
        System.exit(1);
    }
}
