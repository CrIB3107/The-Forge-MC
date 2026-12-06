package com.theforgemc.mineral;

import net.kyori.adventure.text.format.TextColor;
import org.bukkit.Material;

import java.util.List;
import java.util.Set;

/**
 * Ficha de un mineral (inmutable). Se carga desde minerals/*.yml.
 *
 * @param multiplierMin / multiplierMax  rango del multiplicador; si son iguales es fijo.
 *                                       El valor concreto se resuelve al obtener el mineral y se guarda en el ítem.
 * @param dropWeight                     peso relativo dentro de la tabla de recompensas de un yacimiento
 * @param ores                           yacimientos donde puede aparecer (se enlaza en la Fase 3)
 */
public record Mineral(
        String id,
        String displayName,
        Rarity rarity,
        double multiplierMin,
        double multiplierMax,
        Set<Dimension> dimensions,
        String region,
        List<String> ores,
        double dropWeight,
        int amountMin,
        int amountMax,
        Set<ItemCategory> compatibleItems,
        List<TraitRef> traits,
        Material material,
        TextColor color,
        String description
) {

    public boolean isFixedMultiplier() {
        return Double.compare(multiplierMin, multiplierMax) == 0;
    }

    public boolean isCompatibleWith(ItemCategory category) {
        return compatibleItems.contains(category);
    }
}
