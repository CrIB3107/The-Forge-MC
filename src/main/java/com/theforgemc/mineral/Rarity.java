package com.theforgemc.mineral;

import net.kyori.adventure.text.format.TextColor;

import java.util.Locale;

/**
 * Las nueve rarezas del plugin. El orden del enum es el orden de rareza (de menor a mayor).
 * El color coincide con el brillo propuesto para los yacimientos (se usa también en los textos).
 */
public enum Rarity {
    COMMON("#F5D742"),     // amarillo
    UNCOMMON("#4DA6FF"),   // azul
    RARE("#55FF55"),       // verde
    EPIC("#B050FF"),       // morado
    LEGENDARY("#FF9F1C"),  // naranja
    MYTHIC("#FF4040"),     // rojo
    RELIC("#3DEBFF"),      // cian
    EXOTIC("#FF7BD5"),     // rosa
    DIVINE("#FFF1B8");     // blanco dorado

    private final TextColor color;

    Rarity(String hex) {
        this.color = TextColor.fromHexString(hex);
    }

    public TextColor color() {
        return color;
    }

    /** Identificador en minúsculas (también es el nombre del archivo en minerals/). */
    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Devuelve la rareza o null si el texto no es válido. */
    public static Rarity fromId(String text) {
        if (text == null) {
            return null;
        }
        try {
            return valueOf(text.trim().toUpperCase(Locale.ROOT).replace('-', '_'));
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}
