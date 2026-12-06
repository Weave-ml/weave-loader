package org.weavemc.metadata;

import java.util.Objects;

/** A dependency declared by a mod, normalised across ecosystems. */
public record Dependency(String modId, String constraint, DependencyKind kind, ModEcosystem origin) {
    public Dependency {
        Objects.requireNonNull(modId, "modId");
        constraint = constraint == null || constraint.isBlank() ? "*" : constraint.trim();
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(origin, "origin");
    }

    public VersionPredicate predicate() {
        return VersionRange.parse(constraint);
    }

    public boolean matches(String version) {
        return predicate().test(version);
    }
}
