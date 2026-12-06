package org.weavemc.install;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Enumeration;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Extracts native libraries (LWJGL and friends) into {@code natives/}.
 *
 * <p>Modern version profiles ship natives as classified library jars; the game
 * finds them through {@code -Djava.library.path=${natives_directory}}. Old-style
 * profile entries listed natives under a per-OS classifier, which the merged
 * 1.21.1 profiles no longer use.
 */
public final class Natives {
    private Natives() {
    }

    public static int extract(VersionJson version, Path libraries, Path natives) throws IOException {
        Files.createDirectories(natives);
        int extracted = 0;
        RuleEvaluator.Environment environment = RuleEvaluator.Environment.current();
        for (VersionJson.Library library : version.libraries()) {
            if (!library.isNative() || !RuleEvaluator.allows(library.rules(), environment)) {
                continue;
            }
            Path jar = libraries.resolve(library.path());
            if (!Files.isRegularFile(jar)) {
                continue;
            }
            try (ZipFile zip = new ZipFile(jar.toFile())) {
                Enumeration<? extends ZipEntry> entries = zip.entries();
                while (entries.hasMoreElements()) {
                    ZipEntry entry = entries.nextElement();
                    if (entry.isDirectory()) {
                        continue;
                    }
                    String name = entry.getName();
                    if (!(name.endsWith(".so") || name.endsWith(".dll")
                            || name.endsWith(".dylib") || name.endsWith(".jnilib"))) {
                        continue;
                    }
                    Path target = natives.resolve(Path.of(name).getFileName().toString());
                    try (InputStream in = zip.getInputStream(entry)) {
                        Files.copy(in, target, StandardCopyOption.REPLACE_EXISTING);
                    }
                    extracted++;
                }
            }
        }
        return extracted;
    }
}
