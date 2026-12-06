package org.weavemc.metadata;

import java.util.List;
import java.util.Map;

/** Result of resolving a mod set: what loads, what is broken, what to warn about. */
public record ResolutionReport(List<ModInfo> mods, List<ResolutionIssue> issues) {
    public ResolutionReport {
        mods = List.copyOf(mods);
        issues = List.copyOf(issues);
    }

    public boolean hasErrors() {
        return issues.stream().anyMatch(issue -> issue.severity() == Severity.ERROR);
    }

    public List<ResolutionIssue> issues(Severity severity) {
        return issues.stream().filter(issue -> issue.severity() == severity).toList();
    }

    /** Count of loaded mods per ecosystem, for UI badges and logs. */
    public Map<ModEcosystem, Long> ecosystemCounts() {
        return mods.stream().collect(java.util.stream.Collectors.groupingBy(
                ModInfo::ecosystem, java.util.stream.Collectors.counting()));
    }
}
