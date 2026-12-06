package com.theforgemc.mineral;

import java.util.Locale;

public enum Dimension {
    OVERWORLD, NETHER, END;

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
