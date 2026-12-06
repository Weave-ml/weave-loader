package org.weavemc.api;

import java.util.Optional;

/**
 * Environment-specific implementation of the Weave API.
 *
 * <p>The loader installs one implementation before any mod entrypoint runs.
 * Mods must not call this directly; use the values in {@link WeaveContext}.
 */
public interface WeavePlatform {
    WeaveSide side();

    String gameVersion();

    String weaveVersion();

    boolean isModLoaded(String modId);

    String modVersion(String modId);

    static Optional<WeavePlatform> current() {
        return Optional.ofNullable(Holder.INSTANCE);
    }

    static void install(WeavePlatform platform) {
        if (Holder.INSTANCE != null) {
            throw new IllegalStateException("Weave platform already installed");
        }
        Holder.INSTANCE = platform;
    }

    /** Keeps the mutable reference out of mod-visible classes. */
    final class Holder {
        private static volatile WeavePlatform INSTANCE;

        private Holder() {
        }
    }
}
