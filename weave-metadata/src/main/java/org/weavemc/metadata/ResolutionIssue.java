package org.weavemc.metadata;

import java.util.List;

/** One finding from resolving a mixed mod set. */
public record ResolutionIssue(Severity severity, String code, String message, List<String> modIds) {
    public ResolutionIssue {
        modIds = List.copyOf(modIds == null ? List.of() : modIds);
    }

    public static ResolutionIssue error(String code, String message, String... modIds) {
        return new ResolutionIssue(Severity.ERROR, code, message, List.of(modIds));
    }

    public static ResolutionIssue warning(String code, String message, String... modIds) {
        return new ResolutionIssue(Severity.WARNING, code, message, List.of(modIds));
    }

    public static ResolutionIssue info(String code, String message, String... modIds) {
        return new ResolutionIssue(Severity.INFO, code, message, List.of(modIds));
    }
}
