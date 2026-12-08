package org.example.cli;

import org.example.constants.CliDefaults;

import java.nio.file.Path;

/** Аргументы проверки: {@code srcDir diagramFile [compiledDir]}. */
public record CheckArgs(Path sourceDir, Path diagram, Path compiledDir) {

    public static CheckArgs parse(String[] args) {
        return new CheckArgs(
                Path.of(args.length > 0 ? args[0] : CliDefaults.SOURCE_DIR),
                Path.of(args.length > 1 ? args[1] : CliDefaults.OUTPUT_FILE).toAbsolutePath(),
                args.length > 2 ? Path.of(args[2]) : null);
    }
}
