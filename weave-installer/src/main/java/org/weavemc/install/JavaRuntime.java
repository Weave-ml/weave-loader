package org.weavemc.install;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Finds a usable Java 21+ runtime for Minecraft and the installer. */
public final class JavaRuntime {
    private static final Pattern VERSION = Pattern.compile("version \"(\\d+)(?:\\.(\\d+))?");

    private JavaRuntime() {
    }

    public static Optional<Path> locate() {
        String javaHome = System.getenv("JAVA_HOME");
        if (javaHome != null && !javaHome.isBlank()) {
            Path candidate = Paths.get(javaHome, "bin", executable());
            if (Files.isExecutable(candidate)) {
                return Optional.of(candidate);
            }
        }
        String path = System.getenv("PATH");
        if (path != null) {
            for (String entry : path.split(java.io.File.pathSeparator)) {
                Path candidate = Paths.get(entry, executable());
                if (Files.isExecutable(candidate)) {
                    return Optional.of(candidate);
                }
            }
        }
        return Optional.empty();
    }

    public static int majorVersion(Path java) {
        List<String> command = new ArrayList<>();
        command.add(java.toString());
        command.add("-version");
        try {
            Process process = new ProcessBuilder(command).redirectErrorStream(true).start();
            String output = new String(process.getInputStream().readAllBytes());
            if (!process.waitFor(20, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                return -1;
            }
            Matcher matcher = VERSION.matcher(output);
            if (matcher.find()) {
                int major = Integer.parseInt(matcher.group(1));
                return major == 1 && matcher.group(2) != null ? Integer.parseInt(matcher.group(2)) : major;
            }
        } catch (IOException | InterruptedException ignored) {
            Thread.currentThread().interrupt();
        }
        return -1;
    }

    private static String executable() {
        return System.getProperty("os.name", "").toLowerCase().contains("win") ? "java.exe" : "java";
    }
}
