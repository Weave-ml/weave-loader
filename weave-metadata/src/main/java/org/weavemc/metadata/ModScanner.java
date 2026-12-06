package org.weavemc.metadata;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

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
        Path nestedTemp = Files.createTempDirectory("weave-nested-mods");
        try {
            for (Path jar : jars) {
                try {
                    if (ModMetadataReader.read(jar).map(mods::add).isEmpty()) {
                        if (!jar.getFileName().toString().startsWith("connector-")) {
                            problems.add(jar.getFileName() + ": no Weave, Fabric or NeoForge manifest");
                        }
                    }
                    scanNested(jar, nestedTemp, mods, problems);
                } catch (IOException error) {
                    problems.add(jar.getFileName() + ": " + error.getMessage());
                }
            }
        } finally {
            deleteTree(nestedTemp);
        }
        return new ScanResult(List.copyOf(mods), List.copyOf(problems));
    }

    /** Fabric (and some NeoForge) mods bundle modules under META-INF/jars. */
    private static void scanNested(Path jar, Path temp, List<ModInfo> mods, List<String> problems)
            throws IOException {
        try (ZipFile zip = new ZipFile(jar.toFile())) {
            Enumeration<? extends ZipEntry> entries = zip.entries();
            int index = 0;
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                String name = entry.getName();
                boolean bundled = (name.startsWith("META-INF/jars/")
                        || name.startsWith("META-INF/jarjar/"))
                        && name.endsWith(".jar") && !entry.isDirectory();
                if (!bundled) {
                    continue;
                }
                Path extracted = temp.resolve("nested-" + index++ + ".jar");
                try (InputStream in = zip.getInputStream(entry)) {
                    Files.copy(in, extracted, StandardCopyOption.REPLACE_EXISTING);
                }
                try {
                    ModMetadataReader.read(extracted)
                            .map(mod -> mod.withSource(jar))
                            .ifPresent(mods::add);
                } catch (IOException error) {
                    problems.add(jar.getFileName() + "!" + name + ": " + error.getMessage());
                }
            }
        }
    }

    private static void deleteTree(Path root) {
        try (Stream<Path> paths = Files.walk(root)) {
            paths.sorted(Comparator.reverseOrder()).forEach(path -> {
                try {
                    Files.deleteIfExists(path);
                } catch (IOException ignored) {
                    // Best effort: the temporary directory is outside the project.
                }
            });
        } catch (IOException ignored) {
            // Best effort cleanup only.
        }
    }
}
