package com.theforgemc.mineral;

import org.bukkit.World;

import java.util.Locale;

public enum Dimension {
    OVERWORLD, NETHER, END;

    /** Dimensión de un mundo, o null si es de tipo personalizado. */
    public static Dimension fromWorld(World world) {
        return switch (world.getEnvironment()) {
            case NORMAL -> OVERWORLD;
            case NETHER -> NETHER;
            case THE_END -> END;
            default -> null;
        };
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Dimension fromId(String text) {
        if (text == null) {
            return null;
        }
        try {
            return valueOf(text.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
