package org.weavemc.metadata;

/** Normalised dependency relationship across all three metadata formats. */
public enum DependencyKind {
    /** Must be installed and satisfy the constraint. */
    REQUIRED,
    /** Used when present, never a hard failure. */
    OPTIONAL,
    /** Recommended to the user; not enforced. */
    RECOMMENDS,
    /** Suggested to the user; not enforced. */
    SUGGESTS,
    /** Pack is known to break with this mod/version. */
    BREAKS,
    /** Hard incompatibility. */
    CONFLICTS
}
