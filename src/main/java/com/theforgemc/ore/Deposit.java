package com.theforgemc.ore;

import com.theforgemc.mineral.Rarity;
import org.bukkit.Color;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;

import java.util.UUID;

/**
 * Un yacimiento temporal activo. Solo existe en memoria (más una entrada mínima en el journal
 * para restaurar el bloque original si el servidor se cierra de forma inesperada).
 * Se manipula únicamente desde el hilo principal.
 */
public final class Deposit {

    public enum State { ACTIVE, MINING, DEPLETED }

    private final World world;
    private final BlockKey key;
    private final OreFamily family;
    private final Rarity rarity;
    private final BlockData original;
    private final Material displayMaterial;
    private final long expiresAtMs;
    private final UUID spawnedFor;
    private final Particle.DustOptions dust;

    private State state = State.ACTIVE;
    private UUID owner;
    private double progress;
    private long lastTouchedMs;
    private BlockDisplay display;
    private boolean removed;

    public Deposit(World world, BlockKey key, OreFamily family, Rarity rarity, BlockData original,
                   Material displayMaterial, long expiresAtMs, UUID spawnedFor) {
        this.world = world;
        this.key = key;
        this.family = family;
        this.rarity = rarity;
        this.original = original;
        this.displayMaterial = displayMaterial;
        this.expiresAtMs = expiresAtMs;
        this.spawnedFor = spawnedFor;
        this.dust = new Particle.DustOptions(Color.fromRGB(rarity.color().value()), 1.3f);
    }

    public World world() { return world; }
    public BlockKey key() { return key; }
    public int x() { return key.x(); }
    public int y() { return key.y(); }
    public int z() { return key.z(); }
    public OreFamily family() { return family; }
    public Rarity rarity() { return rarity; }
    public BlockData original() { return original; }
    public Material displayMaterial() { return displayMaterial; }
    public long expiresAtMs() { return expiresAtMs; }
    public UUID spawnedFor() { return spawnedFor; }
    public Particle.DustOptions dust() { return dust; }

    public Block block() {
        return world.getBlockAt(key.x(), key.y(), key.z());
    }

    public State state() { return state; }
    public void setState(State state) { this.state = state; }
    public UUID owner() { return owner; }
    public void setOwner(UUID owner) { this.owner = owner; }
    public double progress() { return progress; }
    public void setProgress(double progress) { this.progress = progress; }
    public long lastTouchedMs() { return lastTouchedMs; }
    public void setLastTouchedMs(long lastTouchedMs) { this.lastTouchedMs = lastTouchedMs; }
    public BlockDisplay display() { return display; }
    public void setDisplay(BlockDisplay display) { this.display = display; }
    public boolean removed() { return removed; }
    void markRemoved() { this.removed = true; }
}
