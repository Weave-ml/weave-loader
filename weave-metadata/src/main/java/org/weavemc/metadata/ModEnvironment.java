package org.weavemc.metadata;

/** Side a mod supports, mirrored from Fabric's {@code environment} field. */
public enum ModEnvironment {
    CLIENT,
    SERVER,
    UNIVERSAL;

    public static ModEnvironment parse(String raw) {
        if (raw == null || raw.isBlank() || raw.equals("*")) {
            return UNIVERSAL;
        }
        return switch (raw.trim().toLowerCase()) {
            case "client" -> CLIENT;
            case "server" -> SERVER;
            default -> UNIVERSAL;
        };
    }

    public boolean runsOn(boolean client) {
        return this == UNIVERSAL || (client ? this == CLIENT : this == SERVER);
    }
}
