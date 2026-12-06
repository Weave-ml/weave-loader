package org.weavemc.api;

/** Minimal logging surface so mods do not need a logging dependency. */
public interface WeaveLogger {
    void info(String message);

    void warn(String message);

    void error(String message, Throwable error);

    default void error(String message) {
        error(message, null);
    }
}
