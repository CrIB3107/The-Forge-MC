package com.theforgemc.ore;

import com.theforgemc.TheForgeMCPlugin;
import com.theforgemc.core.Settings;
import com.theforgemc.mineral.Dimension;
import com.theforgemc.mineral.Rarity;
import org.bukkit.Bukkit;
import org.bukkit.Color;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.BlockDisplay;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Gestiona los yacimientos temporales: aparecen al minar bloques normales, viven un tiempo limitado
 * y devuelven su bloque original si nadie los extrae. Todo el estado está en memoria; en SQLite solo
 * se guarda qué bloques fueron sustituidos para poder restaurarlos tras un cierre inesperado.
 */
public final class DepositManager {

    private static final BlockFace[] FACES = {
            BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH, BlockFace.EAST, BlockFace.WEST
    };

    private record ChunkKey(UUID world, int x, int z) { }

    private record JournalRow(String world, int x, int y, int z, String original) { }

    private final TheForgeMCPlugin plugin;
    private final Map<BlockKey, Deposit> deposits = new HashMap<>();
    private final Map<ChunkKey, Integer> chunkCounts = new HashMap<>();
    private final Map<UUID, Long> lastSpawn = new HashMap<>();
    private BukkitTask maintenanceTask;
    private BukkitTask visualTask;

    public DepositManager(TheForgeMCPlugin plugin) {
        this.plugin = plugin;
    }

    // ------------------------------------------------------------------ ciclo de vida

    public void start() {
        restoreJournal();
        maintenanceTask = Bukkit.getScheduler().runTaskTimer(plugin, this::maintenance, 20L, 20L);
        long interval = plugin.config().settings().visualIntervalTicks;
        visualTask = Bukkit.getScheduler().runTaskTimer(plugin, this::visualTick, interval, interval);
    }

    /** Restaura todos los bloques y limpia el journal. Se llama al desactivar el plugin. */
    public void shutdown() {
        if (maintenanceTask != null) {
            maintenanceTask.cancel();
        }
        if (visualTask != null) {
            visualTask.cancel();
        }
        clearAll();
    }

    /** Quita todos los yacimientos devolviendo sus bloques originales. */
    public int clearAll() {
        List<Deposit> copy = new ArrayList<>(deposits.values());
        for (Deposit deposit : copy) {
            remove(deposit, true);
        }
        return copy.size();
    }

    // ------------------------------------------------------------------ consultas

    public Deposit get(Block block) {
        return deposits.get(BlockKey.of(block));
    }

    public boolean isDeposit(Block block) {
        return deposits.containsKey(BlockKey.of(block));
    }

    public Collection<Deposit> all() {
        return deposits.values();
    }

    public int count() {
        return deposits.size();
    }

    private int countFor(UUID player) {
        int n = 0;
        for (Deposit deposit : deposits.values()) {
            if (player.equals(deposit.spawnedFor())) {
                n++;
            }
        }
        return n;
    }

    // ------------------------------------------------------------------ aparición

    /**
     * Se llama cuando un jugador rompe un bloque. Con cierta probabilidad convierte un bloque cercano
     * (con al menos N caras expuestas a aire o agua) en yacimiento. Devuelve el yacimiento o null.
     */
    public Deposit trySpawnNear(Player player, Block broken) {
        Settings s = plugin.config().settings();
        if (!s.depositsEnabled) {
            return null;
        }
        World world = broken.getWorld();
        if (s.disabledWorlds.contains(world.getName())) {
            return null;
        }
        Dimension dimension = Dimension.fromWorld(world);
        if (dimension == null) {
            return null;
        }
        UUID uuid = player.getUniqueId();
        long now = System.currentTimeMillis();
        Long last = lastSpawn.get(uuid);
        if (last != null && now - last < s.spawnCooldownMs) {
            return null;
        }
        if (deposits.size() >= s.maxTotal || countFor(uuid) >= s.maxPerPlayer) {
            return null;
        }
        List<OreFamily> matches = plugin.families().matching(dimension, broken.getType(), broken.getY());
        if (matches.isEmpty()) {
            return null;
        }
        if (ThreadLocalRandom.current().nextDouble() >= s.spawnChance) {
            return null;
        }

        OreFamily family = pickFamily(matches);
        Rarity rarity = pickRarity(family);
        if (rarity == null) {
            return null;
        }
        Block target = findCandidate(broken, family, s);
        if (target == null) {
            return null;
        }
        Deposit deposit = spawn(target, family, rarity, uuid);
        if (deposit != null) {
            lastSpawn.put(uuid, now);
            if (s.spawnSound) {
                player.playSound(target.getLocation().add(0.5, 0.5, 0.5), Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.8f, 1.3f);
            }
        }
        return deposit;
    }

    private OreFamily pickFamily(List<OreFamily> families) {
        if (families.size() == 1) {
            return families.get(0);
        }
        double total = 0;
        for (OreFamily family : families) {
            total += family.spawnWeight();
        }
        double roll = ThreadLocalRandom.current().nextDouble() * total;
        for (OreFamily family : families) {
            roll -= family.spawnWeight();
            if (roll < 0) {
                return family;
            }
        }
        return families.get(families.size() - 1);
    }

    /** Rareza al azar según los pesos de la familia, ignorando las que no tienen minerales asignados. */
    public Rarity pickRarity(OreFamily family) {
        Map<Rarity, Double> usable = new EnumMap<>(Rarity.class);
        double total = 0;
        for (Map.Entry<Rarity, Double> entry : family.rarityWeights().entrySet()) {
            if (plugin.drops().hasPool(family, entry.getKey())) {
                usable.put(entry.getKey(), entry.getValue());
                total += entry.getValue();
            }
        }
        if (total <= 0) {
            return null;
        }
        double roll = ThreadLocalRandom.current().nextDouble() * total;
        Rarity last = null;
        for (Map.Entry<Rarity, Double> entry : usable.entrySet()) {
            last = entry.getKey();
            roll -= entry.getValue();
            if (roll < 0) {
                return entry.getKey();
            }
        }
        return last;
    }

    private Block findCandidate(Block origin, OreFamily family, Settings s) {
        World world = origin.getWorld();
        ThreadLocalRandom random = ThreadLocalRandom.current();
        int r = s.spawnRadius;
        for (int i = 0; i < s.spawnAttempts; i++) {
            int x = origin.getX() + random.nextInt(-r, r + 1);
            int y = origin.getY() + random.nextInt(-r, r + 1);
            int z = origin.getZ() + random.nextInt(-r, r + 1);
            if (y < world.getMinHeight() || y >= world.getMaxHeight() || y < family.minY() || y > family.maxY()) {
                continue;
            }
            if (!world.isChunkLoaded(x >> 4, z >> 4)) {
                continue;
            }
            Block block = world.getBlockAt(x, y, z);
            if (block.equals(origin) || !family.hosts().contains(block.getType())) {
                continue;
            }
            if (deposits.containsKey(BlockKey.of(block))) {
                continue;
            }
            if (exposedFaces(block) < s.minExposedFaces) {
                continue;
            }
            if (tooClose(block, s.minDistanceBetween)) {
                continue;
            }
            return block;
        }
        return null;
    }

    /** Número de caras del bloque en contacto con aire o agua (evita yacimientos enterrados). */
    private int exposedFaces(Block block) {
        World world = block.getWorld();
        int count = 0;
        for (BlockFace face : FACES) {
            int nx = block.getX() + face.getModX();
            int ny = block.getY() + face.getModY();
            int nz = block.getZ() + face.getModZ();
            if (ny < world.getMinHeight() || ny >= world.getMaxHeight() || !world.isChunkLoaded(nx >> 4, nz >> 4)) {
                continue;
            }
            Material type = world.getBlockAt(nx, ny, nz).getType();
            if (type.isAir() || type == Material.WATER) {
                count++;
            }
        }
        return count;
    }

    private boolean tooClose(Block block, double minDistance) {
        if (minDistance <= 0) {
            return false;
        }
        double minSq = minDistance * minDistance;
        for (Deposit other : deposits.values()) {
            if (!other.world().equals(block.getWorld())) {
                continue;
            }
            double dx = other.x() - block.getX();
            double dy = other.y() - block.getY();
            double dz = other.z() - block.getZ();
            if (dx * dx + dy * dy + dz * dz < minSq) {
                return true;
            }
        }
        return false;
    }

    /** Convierte el bloque en yacimiento (sin comprobar condiciones de aparición). */
    public Deposit spawn(Block block, OreFamily family, Rarity rarity, UUID spawnedFor) {
        BlockKey key = BlockKey.of(block);
        if (deposits.containsKey(key)) {
            return null;
        }
        Settings s = plugin.config().settings();
        Material displayMaterial = family.displayBlocks().get(rarity);
        BlockData original = block.getBlockData();

        Deposit deposit = new Deposit(block.getWorld(), key, family, rarity, original, displayMaterial,
                System.currentTimeMillis() + s.lifetimeMs, spawnedFor);

        journalInsert(deposit);
        block.setType(displayMaterial, false);
        deposits.put(key, deposit);
        acquireChunkTicket(deposit);
        if (s.javaGlow) {
            spawnDisplay(deposit);
        }
        return deposit;
    }

    private void spawnDisplay(Deposit deposit) {
        Location location = new Location(deposit.world(), deposit.x(), deposit.y(), deposit.z());
        Color glow = Color.fromRGB(deposit.rarity().color().value());
        BlockData data = deposit.displayMaterial().createBlockData();
        BlockDisplay display = deposit.world().spawn(location, BlockDisplay.class, entity -> {
            entity.setBlock(data);
            entity.setGlowing(true);
            entity.setGlowColorOverride(glow);
            entity.setPersistent(false);
            entity.setInvulnerable(true);
            entity.setGravity(false);
            entity.setVisibleByDefault(false); // solo se muestra a jugadores Java (ver visualTick)
        });
        deposit.setDisplay(display);
    }

    // ------------------------------------------------------------------ eliminación

    /** Elimina el yacimiento. Si {@code restoreBlock}, el bloque vuelve a ser el original. */
    public void remove(Deposit deposit, boolean restoreBlock) {
        if (deposit.removed()) {
            return;
        }
        deposit.markRemoved();
        deposits.remove(deposit.key());
        if (restoreBlock) {
            Block block = deposit.block();
            if (block.getType() == deposit.displayMaterial()) {
                block.setBlockData(deposit.original(), false);
            }
        }
        if (deposit.display() != null) {
            deposit.display().remove();
            deposit.setDisplay(null);
        }
        releaseChunkTicket(deposit);
        journalDelete(deposit);
    }

    /** Yacimiento extraído: desaparece (queda aire) con efectos. */
    public void consume(Deposit deposit) {
        Block block = deposit.block();
        BlockData effectData = deposit.displayMaterial().createBlockData();
        Location center = block.getLocation().add(0.5, 0.5, 0.5);
        remove(deposit, false);
        block.setType(Material.AIR, true);
        World world = deposit.world();
        world.spawnParticle(Particle.BLOCK, center, 40, 0.3, 0.3, 0.3, effectData);
        world.playSound(center, Sound.BLOCK_STONE_BREAK, 1.0f, 0.9f);
        world.playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 0.9f, 1.0f);
    }

    // ------------------------------------------------------------------ tareas periódicas

    private void maintenance() {
        if (deposits.isEmpty()) {
            return;
        }
        long now = System.currentTimeMillis();
        for (Deposit deposit : new ArrayList<>(deposits.values())) {
            if (deposit.block().getType() != deposit.displayMaterial()) {
                remove(deposit, false); // el bloque fue alterado por otra cosa: solo limpiamos
                continue;
            }
            if (deposit.state() == Deposit.State.ACTIVE && now >= deposit.expiresAtMs()) {
                remove(deposit, true);
            }
        }
    }

    private record Near(Deposit deposit, double distanceSq) { }

    private void visualTick() {
        if (deposits.isEmpty()) {
            return;
        }
        Settings s = plugin.config().settings();
        double particleSq = (double) s.particleRange * s.particleRange;
        double glowSq = (double) s.glowRange * s.glowRange;

        for (Player player : Bukkit.getOnlinePlayers()) {
            World world = player.getWorld();
            Location at = player.getLocation();
            boolean bedrock = plugin.floodgate().isBedrock(player);
            List<Near> nearby = new ArrayList<>();

            for (Deposit deposit : deposits.values()) {
                if (!deposit.world().equals(world)) {
                    continue;
                }
                double dx = deposit.x() + 0.5 - at.getX();
                double dy = deposit.y() + 0.5 - at.getY();
                double dz = deposit.z() + 0.5 - at.getZ();
                double distanceSq = dx * dx + dy * dy + dz * dz;

                // Contorno brillante: solo Java (en Bedrock no existe ese efecto)
                BlockDisplay display = deposit.display();
                if (display != null && display.isValid()) {
                    boolean shouldSee = !bedrock && distanceSq <= glowSq;
                    boolean sees = player.canSee(display);
                    if (shouldSee && !sees) {
                        player.showEntity(plugin, display);
                    } else if (!shouldSee && sees) {
                        player.hideEntity(plugin, display);
                    }
                }
                if (s.particles && distanceSq <= particleSq) {
                    nearby.add(new Near(deposit, distanceSq));
                }
            }

            if (!nearby.isEmpty()) {
                nearby.sort(Comparator.comparingDouble(Near::distanceSq));
                int limit = Math.min(nearby.size(), s.particleMaxDeposits);
                for (int i = 0; i < limit; i++) {
                    Deposit deposit = nearby.get(i).deposit();
                    player.spawnParticle(Particle.DUST, deposit.x() + 0.5, deposit.y() + 0.5, deposit.z() + 0.5,
                            s.particleCount, 0.6, 0.6, 0.6, 0.0, deposit.dust());
                }
            }
        }
    }

    // ------------------------------------------------------------------ tickets de chunk

    private void acquireChunkTicket(Deposit deposit) {
        ChunkKey key = new ChunkKey(deposit.world().getUID(), deposit.x() >> 4, deposit.z() >> 4);
        if (chunkCounts.merge(key, 1, Integer::sum) == 1) {
            deposit.world().addPluginChunkTicket(key.x(), key.z(), plugin);
        }
    }

    private void releaseChunkTicket(Deposit deposit) {
        ChunkKey key = new ChunkKey(deposit.world().getUID(), deposit.x() >> 4, deposit.z() >> 4);
        Integer count = chunkCounts.get(key);
        if (count == null) {
            return;
        }
        if (count <= 1) {
            chunkCounts.remove(key);
            deposit.world().removePluginChunkTicket(key.x(), key.z(), plugin);
        } else {
            chunkCounts.put(key, count - 1);
        }
    }

    // ------------------------------------------------------------------ journal (SQLite)

    private void journalInsert(Deposit deposit) {
        String world = deposit.world().getUID().toString();
        String original = deposit.original().getAsString();
        int x = deposit.x();
        int y = deposit.y();
        int z = deposit.z();
        long created = System.currentTimeMillis();
        plugin.data().submit(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "INSERT OR REPLACE INTO deposit_journal (world, x, y, z, original, created) VALUES (?, ?, ?, ?, ?, ?)")) {
                ps.setString(1, world);
                ps.setInt(2, x);
                ps.setInt(3, y);
                ps.setInt(4, z);
                ps.setString(5, original);
                ps.setLong(6, created);
                ps.executeUpdate();
            }
            return null;
        }).exceptionally(error -> {
            plugin.getLogger().warning("No se pudo registrar un yacimiento en el journal: " + error.getMessage());
            return null;
        });
    }

    private void journalDelete(Deposit deposit) {
        String world = deposit.world().getUID().toString();
        int x = deposit.x();
        int y = deposit.y();
        int z = deposit.z();
        plugin.data().submit(connection -> {
            try (PreparedStatement ps = connection.prepareStatement(
                    "DELETE FROM deposit_journal WHERE world = ? AND x = ? AND y = ? AND z = ?")) {
                ps.setString(1, world);
                ps.setInt(2, x);
                ps.setInt(3, y);
                ps.setInt(4, z);
                ps.executeUpdate();
            }
            return null;
        }).exceptionally(error -> {
            plugin.getLogger().warning("No se pudo borrar un yacimiento del journal: " + error.getMessage());
            return null;
        });
    }

    /** Tras un cierre inesperado, devuelve su bloque original a los yacimientos que quedaron en el mundo. */
    private void restoreJournal() {
        List<JournalRow> rows;
        try {
            rows = plugin.data().submit(connection -> {
                List<JournalRow> list = new ArrayList<>();
                try (Statement st = connection.createStatement();
                     ResultSet rs = st.executeQuery("SELECT world, x, y, z, original FROM deposit_journal")) {
                    while (rs.next()) {
                        list.add(new JournalRow(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getString(5)));
                    }
                }
                return list;
            }).join();
        } catch (RuntimeException e) {
            plugin.getLogger().warning("No se pudo leer el journal de yacimientos: " + e.getMessage());
            return;
        }
        if (rows.isEmpty()) {
            return;
        }

        var displayMaterials = plugin.families().allDisplayMaterials();
        int restored = 0;
        for (JournalRow row : rows) {
            World world;
            try {
                world = Bukkit.getWorld(UUID.fromString(row.world()));
            } catch (IllegalArgumentException e) {
                world = null;
            }
            if (world == null) {
                continue; // mundo no cargado: se conserva la fila para más adelante
            }
            try {
                Block block = world.getBlockAt(row.x(), row.y(), row.z());
                if (displayMaterials.contains(block.getType())) {
                    block.setBlockData(Bukkit.createBlockData(row.original()), false);
                    restored++;
                }
            } catch (IllegalArgumentException e) {
                plugin.getLogger().warning("Dato original inválido en el journal: " + row.original());
            }
            String worldId = row.world();
            int x = row.x();
            int y = row.y();
            int z = row.z();
            plugin.data().submit(connection -> {
                try (PreparedStatement ps = connection.prepareStatement(
                        "DELETE FROM deposit_journal WHERE world = ? AND x = ? AND y = ? AND z = ?")) {
                    ps.setString(1, worldId);
                    ps.setInt(2, x);
                    ps.setInt(3, y);
                    ps.setInt(4, z);
                    ps.executeUpdate();
                }
                return null;
            });
        }
        if (restored > 0) {
            plugin.getLogger().info("Se restauraron " + restored + " bloques de yacimientos que quedaron tras un cierre inesperado.");
        }
    }
}
