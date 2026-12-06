package org.weavemc.metadata;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

/**
 * Version value with Maven-style ordering.
 *
 * <p>Handles the versions Weave actually sees: {@code 1.21.1}, {@code 21.1.268},
 * {@code 0.16.14}, {@code 1.0.0-beta.2}, {@code 0.116.19+1.21.1}. Build metadata
 * after {@code +} is ignored, as SemVer requires.
 */
public final class Version implements Comparable<Version> {
    private final String raw;
    private final List<Token> tokens;

    private Version(String raw) {
        this.raw = raw;
        this.tokens = tokenize(raw);
    }

    public static Version parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return new Version("0");
        }
        String cleaned = raw.trim();
        int plus = cleaned.indexOf('+');
        if (plus >= 0) {
            cleaned = cleaned.substring(0, plus);
        }
        return new Version(cleaned);
    }

    public String raw() {
        return raw;
    }

    private record Token(boolean numeric, long number, String text) {
    }

    private static List<Token> tokenize(String value) {
        List<Token> out = new ArrayList<>();
        StringBuilder buf = new StringBuilder();
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            if (c == '.' || c == '-' || c == '_' || c == '+') {
                flush(out, buf);
            } else {
                buf.append(c);
            }
        }
        flush(out, buf);
        if (out.isEmpty()) {
            out.add(new Token(true, 0, "0"));
        }
        return out;
    }

    private static void flush(List<Token> out, StringBuilder buf) {
        if (buf.isEmpty()) {
            return;
        }
        String text = buf.toString();
        buf.setLength(0);
        if (text.chars().allMatch(Character::isDigit)) {
            try {
                out.add(new Token(true, Long.parseLong(text), text));
                return;
            } catch (NumberFormatException ignored) {
                // fall through to string token for absurdly long numeric parts
            }
        }
        out.add(new Token(false, 0, text.toLowerCase(Locale.ROOT)));
    }

    private static int qualifierRank(String qualifier) {
        return switch (qualifier) {
            case "alpha", "a" -> -5;
            case "beta", "b" -> -4;
            case "milestone", "m" -> -3;
            case "pre", "preview" -> -2;
            case "rc", "cr" -> -1;
            case "snapshot" -> -1;
            case "sp" -> 1;
            default -> -1;
        };
    }

    private static int compareToken(Token left, Token right) {
        if (left == null && right == null) {
            return 0;
        }
        if (left == null) {
            // Missing segments behave like release: greater than a qualifier,
            // equal to a numeric zero.
            return right.numeric() ? -Long.compare(0, right.number()) : 1;
        }
        if (right == null) {
            return left.numeric() ? Long.compare(left.number(), 0) : -1;
        }
        if (left.numeric() && right.numeric()) {
            return Long.compare(left.number(), right.number());
        }
        if (left.numeric()) {
            return 1;
        }
        if (right.numeric()) {
            return -1;
        }
        int rank = Integer.compare(qualifierRank(left.text()), qualifierRank(right.text()));
        return rank != 0 ? rank : left.text().compareTo(right.text());
    }

    @Override
    public int compareTo(Version other) {
        int max = Math.max(tokens.size(), other.tokens.size());
        for (int i = 0; i < max; i++) {
            Token left = i < tokens.size() ? tokens.get(i) : null;
            Token right = i < other.tokens.size() ? other.tokens.get(i) : null;
            int cmp = compareToken(left, right);
            if (cmp != 0) {
                return cmp;
            }
        }
        return 0;
    }

    public boolean isAtLeast(Version other) {
        return compareTo(other) >= 0;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Version other && compareTo(other) == 0;
    }

    @Override
    public int hashCode() {
        return Objects.hash(raw.toLowerCase(Locale.ROOT));
    }

    @Override
    public String toString() {
        return raw;
    }
}
