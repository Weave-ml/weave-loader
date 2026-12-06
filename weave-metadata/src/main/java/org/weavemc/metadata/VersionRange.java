package org.weavemc.metadata;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Parses both constraint dialects Weave has to understand.
 *
 * <ul>
 *   <li>Fabric / SemVer: {@code *}, {@code >=1.0.0}, {@code >=1.0.0 <2.0.0},
 *       {@code ~1.2.3}, {@code ^1.2.3}, {@code 1.2.x}, {@code >=1.0.0 || <0.5.0}</li>
 *   <li>Maven (NeoForge): {@code [1.0,2.0)}, {@code [1.0,)}, {@code (,1.0]},
 *       {@code [1.0]}, {@code 1.0} (soft requirement, interpreted as {@code >=1.0})</li>
 * </ul>
 *
 * <p>A bare version is treated as "this version or newer" in both dialects.
 * Maven defines a soft requirement that way, and Fabric mods in the wild use
 * bare versions to mean a minimum.
 */
public final class VersionRange implements VersionPredicate {
    private final String raw;
    private final List<List<Bound>> alternatives;

    private VersionRange(String raw, List<List<Bound>> alternatives) {
        this.raw = raw;
        this.alternatives = List.copyOf(alternatives);
    }

    public static VersionRange parse(String input) {
        String raw = input == null || input.isBlank() ? "*" : input.trim();
        List<List<Bound>> alternatives = new ArrayList<>();
        for (String alternative : raw.split("\\|\\|")) {
            String part = alternative.trim();
            if (part.isEmpty()) {
                continue;
            }
            alternatives.add(parseAlternative(part));
        }
        if (alternatives.isEmpty()) {
            alternatives.add(List.of());
        }
        return new VersionRange(raw, alternatives);
    }

    public boolean isAny() {
        return alternatives.stream().allMatch(List::isEmpty);
    }

    public String raw() {
        return raw;
    }

    private static List<Bound> parseAlternative(String input) {
        char first = input.charAt(0);
        if (first == '[' || first == '(') {
            return List.of(parseBracket(input));
        }

        List<Bound> bounds = new ArrayList<>();
        String pending = "";
        for (String token : input.split("[,\\s]+")) {
            if (token.isBlank() || token.equals("*")) {
                continue;
            }
            if (isOperator(token)) {
                pending = token;
                continue;
            }
            addToken(bounds, pending + token);
            pending = "";
        }
        return bounds;
    }

    private static boolean isOperator(String token) {
        return switch (token) {
            case ">=", "<=", ">", "<", "=", "~", "^" -> true;
            default -> false;
        };
    }

    private static void addToken(List<Bound> bounds, String token) {
        String trimmed = token.trim();
        if (trimmed.isEmpty()) {
            return;
        }
        String op = "";
        for (String candidate : List.of(">=", "<=", ">", "<", "=", "~", "^")) {
            if (trimmed.startsWith(candidate)) {
                op = candidate;
                trimmed = trimmed.substring(candidate.length()).trim();
                break;
            }
        }
        if (trimmed.isEmpty()) {
            return;
        }
        if (isWildcard(trimmed)) {
            addWildcard(bounds, trimmed);
            return;
        }
        Version version = Version.parse(trimmed);
        switch (op) {
            case ">=" -> bounds.add(new SimpleBound(Op.GE, version));
            case ">" -> bounds.add(new SimpleBound(Op.GT, version));
            case "<=" -> bounds.add(new SimpleBound(Op.LE, version));
            case "<" -> bounds.add(new SimpleBound(Op.LT, version));
            case "=" -> bounds.add(new SimpleBound(Op.EQ, version));
            case "~" -> {
                bounds.add(new SimpleBound(Op.GE, version));
                bounds.add(new SimpleBound(Op.LT, bump(version, 1, trimmed)));
            }
            case "^" -> {
                bounds.add(new SimpleBound(Op.GE, version));
                bounds.add(new SimpleBound(Op.LT, caretUpper(version, trimmed)));
            }
            default -> bounds.add(new SimpleBound(Op.GE, version));
        }
    }

    private static boolean isWildcard(String token) {
        String lower = token.toLowerCase(Locale.ROOT);
        return lower.equals("x") || lower.equals("*") || lower.contains(".x") || lower.contains(".*");
    }

    private static void addWildcard(List<Bound> bounds, String token) {
        String lower = token.toLowerCase(Locale.ROOT);
        if (lower.equals("x") || lower.equals("*")) {
            return;
        }
        String[] parts = lower.split("\\.");
        List<Long> prefix = new ArrayList<>();
        boolean wildcardSeen = false;
        for (String part : parts) {
            if (part.equals("x") || part.equals("*")) {
                wildcardSeen = true;
                continue;
            }
            if (wildcardSeen) {
                break;
            }
            try {
                prefix.add(Long.parseLong(part));
            } catch (NumberFormatException ignored) {
                return;
            }
        }
        if (prefix.isEmpty()) {
            return;
        }
        StringBuilder lowerText = new StringBuilder();
        for (Long value : prefix) {
            if (!lowerText.isEmpty()) {
                lowerText.append('.');
            }
            lowerText.append(value);
        }
        bounds.add(new SimpleBound(Op.GE, Version.parse(lowerText.toString())));

        StringBuilder upperText = new StringBuilder();
        for (int i = 0; i < prefix.size(); i++) {
            if (!upperText.isEmpty()) {
                upperText.append('.');
            }
            upperText.append(i == prefix.size() - 1 ? prefix.get(i) + 1 : prefix.get(i));
        }
        bounds.add(new SimpleBound(Op.LT, Version.parse(upperText.toString())));
    }

    /** {@code ~1.2.3} -> next minor, {@code ~1} -> next major. */
    private static Version bump(Version version, int segment, String source) {
        String[] parts = source.split("\\.");
        int keep = Math.max(1, parts.length - 1);
        StringBuilder upper = new StringBuilder();
        for (int i = 0; i < keep; i++) {
            if (!upper.isEmpty()) {
                upper.append('.');
            }
            long value = i < parts.length ? parsePart(parts[i]) : 0;
            upper.append(i == keep - 1 ? value + 1 : value);
        }
        return Version.parse(upper.toString());
    }

    /** {@code ^1.2.3} -> 2.0.0, {@code ^0.2.3} -> 0.3.0, {@code ^0.0.3} -> 0.0.4. */
    private static Version caretUpper(Version version, String source) {
        String[] parts = source.split("\\.");
        long major = parts.length > 0 ? parsePart(parts[0]) : 0;
        long minor = parts.length > 1 ? parsePart(parts[1]) : 0;
        if (major > 0) {
            return Version.parse((major + 1) + ".0.0");
        }
        if (minor > 0) {
            return Version.parse("0." + (minor + 1) + ".0");
        }
        long patch = parts.length > 2 ? parsePart(parts[2]) : 0;
        return Version.parse("0.0." + (patch + 1));
    }

    private static long parsePart(String part) {
        try {
            return Long.parseLong(part);
        } catch (NumberFormatException ignored) {
            return 0;
        }
    }

    private static Bound parseBracket(String input) {
        char close = input.indexOf(']') >= 0 ? ']' : ')';
        int end = input.lastIndexOf(close);
        if (end < 0) {
            end = input.length();
        }
        String inner = input.substring(1, Math.min(end, input.length()));
        boolean lowerInclusive = input.charAt(0) == '[';
        boolean upperInclusive = close == ']';
        String[] parts = inner.split(",", -1);
        if (parts.length == 1) {
            Version exact = Version.parse(parts[0].trim());
            return new ExactBound(exact);
        }
        return new BracketBound(
                parts[0].isBlank() ? null : Version.parse(parts[0].trim()), lowerInclusive,
                parts[1].isBlank() ? null : Version.parse(parts[1].trim()), upperInclusive);
    }

    @Override
    public boolean test(Version version) {
        for (List<Bound> alternative : alternatives) {
            boolean ok = true;
            for (Bound bound : alternative) {
                if (!bound.test(version)) {
                    ok = false;
                    break;
                }
            }
            if (ok) {
                return true;
            }
        }
        return false;
    }

    @Override
    public String toString() {
        return raw;
    }

    private enum Op {
        GE, GT, LE, LT, EQ
    }

    private sealed interface Bound permits SimpleBound, ExactBound, BracketBound {
        boolean test(Version version);
    }

    private record SimpleBound(Op op, Version version) implements Bound {
        @Override
        public boolean test(Version candidate) {
            int cmp = candidate.compareTo(version);
            return switch (op) {
                case GE -> cmp >= 0;
                case GT -> cmp > 0;
                case LE -> cmp <= 0;
                case LT -> cmp < 0;
                case EQ -> cmp == 0;
            };
        }
    }

    private static final class ExactBound implements Bound {
        private final Version version;

        private ExactBound(Version version) {
            this.version = version;
        }

        @Override
        public boolean test(Version candidate) {
            return candidate.compareTo(version) == 0;
        }
    }

    private record BracketBound(Version lower, boolean lowerInclusive, Version upper, boolean upperInclusive)
            implements Bound {
        @Override
        public boolean test(Version candidate) {
            if (lower != null) {
                int cmp = candidate.compareTo(lower);
                if (lowOrHigh(cmp, lowerInclusive)) {
                    return false;
                }
            }
            if (upper != null) {
                int cmp = candidate.compareTo(upper);
                return !highOrLow(cmp, upperInclusive);
            }
            return true;
        }

        private static boolean lowOrHigh(int cmp, boolean inclusive) {
            return inclusive ? cmp < 0 : cmp <= 0;
        }

        private static boolean highOrLow(int cmp, boolean inclusive) {
            return inclusive ? cmp > 0 : cmp >= 0;
        }
    }
}
