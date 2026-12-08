package org.example.cli;

import org.example.constants.Anchor;
import org.example.constants.CliDefaults;

import java.nio.file.Path;

/**
 * Аргументы генерации: {@code srcDir [outFile] [projectName] [compiledDir] [variant] [anchor]}.
 * {@code compiledDir} можно пропустить значением {@code -}. {@code variant}: 0 = лучшая раскладка, больше = другая.
 * {@code anchor}: top-left, top-right, middle, bottom-left, bottom-right.
 */
public record GenerateArgs(Path sourceDir, Path output, String projectName, Path compiledDir,
                           int variant, Anchor anchor) {

    public static GenerateArgs parse(String[] args) {
        Path compiled = null;
        if (args.length > 3 && !args[3].equals(CliDefaults.SKIP_ARG) && !args[3].isBlank()) {
            compiled = Path.of(args[3]);
        }
        return new GenerateArgs(
                Path.of(arg(args, 0, CliDefaults.SOURCE_DIR)),
                Path.of(arg(args, 1, CliDefaults.OUTPUT_FILE)).toAbsolutePath(),
                arg(args, 2, CliDefaults.PROJECT_NAME),
                compiled,
                args.length > 4 ? Integer.parseInt(args[4].trim()) : CliDefaults.LAYOUT_VARIANT,
                Anchor.parse(args.length > 5 ? args[5] : null));
    }

    private static String arg(String[] args, int i, String fallback) {
        return args.length > i ? args[i] : fallback;
    }
}
