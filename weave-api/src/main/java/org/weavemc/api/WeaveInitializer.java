package org.weavemc.api;

/**
 * Entry point for a native Weave mod.
 *
 * <p>A Weave mod declares this implementation in {@code weave.mod.json}:
 * <pre>{@code
 * "entrypoints": { "main": ["com.example.ExampleMod"] }
 * }</pre>
 */
@FunctionalInterface
public interface WeaveInitializer {
    void onInitialize(WeaveContext context);
}
