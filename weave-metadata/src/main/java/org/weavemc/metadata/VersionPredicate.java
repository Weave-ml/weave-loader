package org.weavemc.metadata;

/** Tests whether a concrete version satisfies a declared constraint. */
@FunctionalInterface
public interface VersionPredicate {
    boolean test(Version version);

    default boolean test(String version) {
        return test(Version.parse(version));
    }
}
