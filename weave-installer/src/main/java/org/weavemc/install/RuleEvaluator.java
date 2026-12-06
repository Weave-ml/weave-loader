package org.weavemc.install;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/** Implements Mojang's rule semantics: last matching rule wins; no rules means allow. */
public final class RuleEvaluator {
    private RuleEvaluator() {
    }

    public record Environment(String osName, String osArch, String osVersion, Map<String, Boolean> features) {
        public Environment {
            features = Map.copyOf(features == null ? Map.of() : features);
        }

        public static Environment current() {
            return new Environment(platformName(), normalizeArch(System.getProperty("os.arch")),
                    System.getProperty("os.version", ""), Map.of());
        }

        public Environment withFeature(String name, boolean value) {
            Map<String, Boolean> merged = new java.util.HashMap<>(features);
            merged.put(name, value);
            return new Environment(osName, osArch, osVersion, merged);
        }

        private static String platformName() {
            String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
            if (os.contains("win")) {
                return "windows";
            }
            if (os.contains("mac") || os.contains("darwin")) {
                return "osx";
            }
            return "linux";
        }

        private static String normalizeArch(String arch) {
            String value = arch == null ? "" : arch.toLowerCase(Locale.ROOT);
            if (value.equals("amd64") || value.equals("x86_64")) {
                return "x64";
            }
            if (value.equals("aarch64") || value.equals("arm64")) {
                return "arm64";
            }
            if (value.equals("x86") || value.equals("i386") || value.equals("i686")) {
                return "x86";
            }
            return value;
        }
    }

    public static boolean allows(List<VersionJson.Rule> rules, Environment environment) {
        if (rules == null || rules.isEmpty()) {
            return true;
        }
        boolean allowed = false;
        for (VersionJson.Rule rule : rules) {
            if (matches(rule, environment)) {
                allowed = "allow".equals(rule.action());
            }
        }
        return allowed;
    }

    private static boolean matches(VersionJson.Rule rule, Environment environment) {
        VersionJson.OperatingSystem os = rule.os();
        if (os != null) {
            if (os.name() != null && !os.name().equalsIgnoreCase(environment.osName())) {
                return false;
            }
            if (os.arch() != null && !os.arch().equalsIgnoreCase(environment.osArch())) {
                return false;
            }
            if (os.version() != null && !Pattern.compile(os.version()).matcher(environment.osVersion()).find()) {
                return false;
            }
        }
        for (Map.Entry<String, Boolean> feature : rule.features().entrySet()) {
            boolean actual = environment.features().getOrDefault(feature.getKey(), false);
            if (actual != feature.getValue()) {
                return false;
            }
        }
        return true;
    }
}
