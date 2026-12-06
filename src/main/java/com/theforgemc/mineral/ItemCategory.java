package com.theforgemc.mineral;

import java.util.Locale;

/** Tipos de objeto con los que un mineral es compatible. */
public enum ItemCategory {
    WEAPON, ARMOR, TOOL;

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ItemCategory fromId(String text) {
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
