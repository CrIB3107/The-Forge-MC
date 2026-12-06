package com.theforgemc.core;

import com.theforgemc.mineral.Rarity;
import org.bukkit.configuration.file.FileConfiguration;

import java.util.EnumMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

/**
 * Valores de config.yml ya leídos (se reconstruye en cada /tf reload).
 * Los valores por defecto de aquí coinciden con los del config.yml embebido.
 */
public final class Settings {

    // --- yacimientos ---
    public final boolean depositsEnabled;
    public final Set<String> disabledWorlds;
    public final double spawnChance;
    public final long spawnCooldownMs;
    public final int spawnRadius;
    public final int spawnAttempts;
    public final int minExposedFaces;
    public final double minDistanceBetween;
    public final long lifetimeMs;
    public final int maxPerPlayer;
    public final int maxTotal;
    public final boolean spawnSound;

    // --- minería ---
    public final int reach;
    public final int swingTimeoutTicks;
    public final boolean requireSwing;
    public final boolean requireSwingBedrock;
    public final int lostTargetGraceTicks;
    public final long progressKeepMs;
    public final int fatigueAmplifier;
    public final double upgradeChance;
    private final Map<Rarity, Double> rarityTime = new EnumMap<>(Rarity.class);

    // --- visuales ---
    public final boolean particles;
    public final int particleRange;
    public final int particleMaxDeposits;
    public final int particleCount;
    public final int visualIntervalTicks;
    public final boolean javaGlow;
    public final int glowRange;
    public final boolean bossbar;
    public final double bossbarRange;

    public Settings(FileConfiguration c) {
        depositsEnabled = c.getBoolean("deposits.enabled", true);
        disabledWorlds = new HashSet<>(c.getStringList("deposits.disabled-worlds"));
        spawnChance = clamp(c.getDouble("deposits.spawn-chance", 0.04), 0, 1);
        spawnCooldownMs = Math.max(0, (long) (c.getDouble("deposits.spawn-cooldown-seconds", 6) * 1000));
        spawnRadius = Math.max(1, c.getInt("deposits.spawn-radius", 5));
        spawnAttempts = Math.max(1, c.getInt("deposits.spawn-attempts", 40));
        minExposedFaces = Math.max(0, c.getInt("deposits.min-exposed-faces", 2));
        minDistanceBetween = Math.max(0, c.getDouble("deposits.min-distance-between", 4));
        lifetimeMs = Math.max(10, c.getInt("deposits.lifetime-seconds", 300)) * 1000L;
        maxPerPlayer = Math.max(1, c.getInt("deposits.max-per-player", 3));
        maxTotal = Math.max(1, c.getInt("deposits.max-total", 150));
        spawnSound = c.getBoolean("deposits.spawn-sound", true);

        reach = Math.max(3, Math.min(8, c.getInt("mining.reach", 6)));
        swingTimeoutTicks = Math.max(4, c.getInt("mining.swing-timeout-ticks", 20));
        requireSwing = c.getBoolean("mining.require-swing", true);
        requireSwingBedrock = c.getBoolean("mining.require-swing-bedrock", true);
        lostTargetGraceTicks = Math.max(0, c.getInt("mining.lost-target-grace-ticks", 8));
        progressKeepMs = Math.max(0, (long) (c.getDouble("mining.progress-keep-seconds", 3) * 1000));
        fatigueAmplifier = Math.max(0, Math.min(10, c.getInt("mining.fatigue-amplifier", 4)));
        upgradeChance = clamp(c.getDouble("mining.upgrade-chance", 0.02), 0, 1);
        double[] defaults = {1.0, 1.6, 2.5, 4.0, 6.0, 8.0, 10.0, 12.0, 15.0};
        for (Rarity rarity : Rarity.values()) {
            rarityTime.put(rarity, Math.max(0.1,
                    c.getDouble("mining.rarity-time-multiplier." + rarity.id(), defaults[rarity.ordinal()])));
        }

        particles = c.getBoolean("visuals.particles", true);
        particleRange = Math.max(4, c.getInt("visuals.particle-range", 24));
        particleMaxDeposits = Math.max(1, c.getInt("visuals.particle-max-deposits", 6));
        particleCount = Math.max(1, c.getInt("visuals.particle-count", 3));
        visualIntervalTicks = Math.max(2, c.getInt("visuals.interval-ticks", 10));
        javaGlow = c.getBoolean("visuals.java-glow", true);
        glowRange = Math.max(8, c.getInt("visuals.glow-range", 40));
        bossbar = c.getBoolean("visuals.bossbar", true);
        bossbarRange = Math.max(2, c.getDouble("visuals.bossbar-range", 6));
    }

    public double rarityTimeMultiplier(Rarity rarity) {
        return rarityTime.get(rarity);
    }

    private static double clamp(double v, double min, double max) {
        return Math.max(min, Math.min(max, v));
    }
}
