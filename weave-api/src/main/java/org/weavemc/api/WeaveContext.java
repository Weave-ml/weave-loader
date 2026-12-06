package org.weavemc.api;

import java.nio.file.Path;

/**
 * Read-only view of the running game handed to a native Weave mod.
 *
 * <p>The interface is intentionally small. Everything that differs between the
 * Fabric and NeoForge platforms is exposed through {@link WeavePlatform}
 * implementations, so a Weave mod never imports platform classes directly.
 */
public interface WeaveContext {
    String modId();

    WeaveSide side();

    Path gameDirectory();

    Path configDirectory();

    /** Version of the Minecraft game, e.g. {@code 1.21.1}. */
    String gameVersion();

    /** Version of the Weave loader itself. */
    String weaveVersion();

    /** True when a mod with this id is present in the current instance. */
    boolean isModLoaded(String modId);

    /** Version of a loaded mod, or {@code null} when it is not present. */
    String modVersion(String modId);

    WeaveLogger logger();
}
