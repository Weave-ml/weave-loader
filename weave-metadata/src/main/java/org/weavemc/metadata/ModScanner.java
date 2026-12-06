package org.weavemc.metadata;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

/** Scans a mods directory (non-recursive, like the loaders do). */
public final class ModScanner {
    private ModScanner() {
    }

    public record ScanResult(List<ModInfo> mods, List<String> problems) {
        public boolean hasProblems() {
            return !problems.isEmpty();
        }
    }

    public static ScanResult scan(Path modsDirectory) throws IOException {
        if (!Files.isDirectory(modsDirectory)) {
            return new ScanResult(List.of(), List.of());
        }
        List<ModInfo> mods = new ArrayList<>();
        List<String> problems = new ArrayList<>();
        List<Path> jars;
        try (Stream<Path> stream = Files.list(modsDirectory)) {
            jars = stream
                    .filter(Files::isRegularFile)
                    .filter(path -> path.getFileName().toString().toLowerCase().endsWith(".jar"))
                    .sorted(Comparator.comparing(path -> path.getFileName().toString()))
                    .toList();
        }
        for (Path jar : jars) {
            try {
                ModMetadataReader.read(jar).ifPresentOrElse(
                        mods::add,
                        () -> problems.add(jar.getFileName() + ": no Weave, Fabric or NeoForge manifest"));
            } catch (IOException error) {
                problems.add(jar.getFileName() + ": " + error.getMessage());
            }
        }
        return new ScanResult(List.copyOf(mods), List.copyOf(problems));
    }
}
