package com.theforgemc.ore;

import org.bukkit.block.Block;

import java.util.UUID;

/** Posición de bloque utilizable como clave de mapa. */
public record BlockKey(UUID world, int x, int y, int z) {

    public static BlockKey of(Block block) {
        return new BlockKey(block.getWorld().getUID(), block.getX(), block.getY(), block.getZ());
    }
}
