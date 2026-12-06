package com.theforgemc.ore;

import com.theforgemc.mineral.Dimension;
import com.theforgemc.mineral.Rarity;
import org.bukkit.Material;

import java.util.Map;
import java.util.Set;

/**
 * Familia de roca (piedra normal, piedra profunda...). Define dónde pueden aparecer sus yacimientos,
 * qué pico exigen, cuánto cuesta extraerlos y con qué bloque se muestra cada rareza.
 *
 * @param hosts          bloques que pueden convertirse en yacimiento de esta familia
 * @param rarityWeights  probabilidad relativa de cada rareza al generar un yacimiento
 * @param displayBlocks  bloque vanilla con el que se muestra cada rareza
 */
public record OreFamily(
        String id,
        String displayName,
        Dimension dimension,
        Set<Material> hosts,
        int requiredPickaxeLevel,
        double baseSeconds,
        int minY,
        int maxY,
        double spawnWeight,
        Map<Rarity, Double> rarityWeights,
        Map<Rarity, Material> displayBlocks
) {
}
