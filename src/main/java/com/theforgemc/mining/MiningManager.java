package com.theforgemc.mining;

import com.theforgemc.TheForgeMCPlugin;
import com.theforgemc.core.LangManager;
import com.theforgemc.core.Settings;
import com.theforgemc.mineral.Rarity;
import com.theforgemc.ore.Deposit;
import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.scheduler.BukkitTask;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Sesiones de minería de yacimientos (una por jugador) y la barra (BossBar) informativa.
 *
 * Cómo funciona: el jugador empieza a picar un yacimiento (BlockDamageEvent). Se aplica Mining Fatigue
 * para que el cliente no rompa el bloque por su cuenta, y el progreso lo calcula el servidor cada
 * 2 ticks. La sesión se cancela si deja de picar (BlockDamageAbortEvent o sin golpes), mira a otro
 * bloque, cambia de ítem o se aleja. Al llegar al 100 % se entrega el botín una sola vez.
 */
public final class MiningManager {

    /** Cada cuántos ticks se procesan las sesiones. */
    private static final int PERIOD_TICKS = 2;
    private static final double PERIOD_SECONDS = PERIOD_TICKS / 20.0;

    private static final class Session {
        final Player player;
        final Deposit deposit;
        final int slot;
        final boolean locked;
        final double totalSeconds;
        int lastSwingTick;
        int invalidTicks;
        boolean fatigueApplied;

        Session(Player player, Deposit deposit, int slot, boolean locked, double totalSeconds, int tick) {
            this.player = player;
            this.deposit = deposit;
            this.slot = slot;
            this.locked = locked;
            this.totalSeconds = totalSeconds;
            this.lastSwingTick = tick;
        }
    }

    private static final class Hud {
        final BossBar bar = BossBar.bossBar(Component.empty(), 0f, BossBar.Color.WHITE, BossBar.Overlay.PROGRESS);
        boolean shown;
        String lastKey = "";
    }

    private final TheForgeMCPlugin plugin;
    private final Map<UUID, Session> sessions = new HashMap<>();
    private final Map<UUID, Hud> huds = new HashMap<>();
    private BukkitTask task;
    private int counter;

    public MiningManager(TheForgeMCPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        task = Bukkit.getScheduler().runTaskTimer(plugin, this::tick, PERIOD_TICKS, PERIOD_TICKS);
    }

    public void shutdown() {
        if (task != null) {
            task.cancel();
        }
        for (Session session : new ArrayList<>(sessions.values())) {
            end(session);
        }
        for (Map.Entry<UUID, Hud> entry : huds.entrySet()) {
            Player player = Bukkit.getPlayer(entry.getKey());
            if (player != null && entry.getValue().shown) {
                player.hideBossBar(entry.getValue().bar);
            }
        }
        huds.clear();
    }

    // ------------------------------------------------------------------ entrada desde los eventos

    /** El jugador empieza a picar un yacimiento. */
    public void startSession(Player player, Deposit deposit) {
        Settings s = plugin.config().settings();
        LangManager lang = plugin.lang();

        if (player.getGameMode() != GameMode.SURVIVAL) {
            player.sendActionBar(lang.component("mining-survival-only"));
            return;
        }

        Session existing = sessions.get(player.getUniqueId());
        if (existing != null) {
            if (existing.deposit == deposit) {
                existing.lastSwingTick = Bukkit.getCurrentTick();
                return;
            }
            end(existing);
        }

        if (deposit.state() == Deposit.State.MINING && deposit.owner() != null
                && !deposit.owner().equals(player.getUniqueId()) && sessions.containsKey(deposit.owner())) {
            player.sendActionBar(lang.component("mining-in-use"));
            return;
        }

        ItemStack hand = player.getInventory().getItemInMainHand();
        int level = plugin.pickaxes().levelOf(hand);
        int required = deposit.family().requiredPickaxeLevel();
        boolean locked = level < required;
        if (locked) {
            player.sendActionBar(lang.component("mining-need-pickaxe", "level", String.valueOf(required)));
        }

        long now = System.currentTimeMillis();
        if (now - deposit.lastTouchedMs() > s.progressKeepMs) {
            deposit.setProgress(0);
        }

        double total = deposit.family().baseSeconds()
                * s.rarityTimeMultiplier(deposit.rarity())
                / Math.max(0.1, plugin.pickaxes().speedOf(hand));
        Session session = new Session(player, deposit, player.getInventory().getHeldItemSlot(), locked, total,
                Bukkit.getCurrentTick());
        sessions.put(player.getUniqueId(), session);
        if (!locked) {
            deposit.setState(Deposit.State.MINING);
            deposit.setOwner(player.getUniqueId());
        }
        applyFatigue(session);
    }

    public void onSwing(Player player) {
        Session session = sessions.get(player.getUniqueId());
        if (session != null) {
            session.lastSwingTick = Bukkit.getCurrentTick();
        }
    }

    /** El jugador dejó de picar ese bloque. */
    public void onAbort(Player player, Block block) {
        Session session = sessions.get(player.getUniqueId());
        if (session != null && session.deposit.x() == block.getX() && session.deposit.y() == block.getY()
                && session.deposit.z() == block.getZ()) {
            end(session);
        }
    }

    public void endSession(Player player) {
        Session session = sessions.get(player.getUniqueId());
        if (session != null) {
            end(session);
        }
    }

    public void onQuit(Player player) {
        endSession(player);
        Hud hud = huds.remove(player.getUniqueId());
        if (hud != null && hud.shown) {
            player.hideBossBar(hud.bar);
        }
    }

    // ------------------------------------------------------------------ bucle principal

    private void tick() {
        counter++;
        Settings s = plugin.config().settings();
        int nowTick = Bukkit.getCurrentTick();

        for (Session session : new ArrayList<>(sessions.values())) {
            Player player = session.player;
            Deposit deposit = session.deposit;

            if (!player.isOnline() || player.isDead() || deposit.removed()
                    || deposit.state() == Deposit.State.DEPLETED) {
                end(session);
                continue;
            }

            if (isValid(session, s, nowTick)) {
                session.invalidTicks = 0;
                if (counter % 5 == 0) {
                    applyFatigue(session); // refresca el efecto mientras la sesión sigue viva
                }
                if (!session.locked) {
                    deposit.setProgress(Math.min(1.0, deposit.progress() + PERIOD_SECONDS / session.totalSeconds));
                    deposit.setLastTouchedMs(System.currentTimeMillis());
                    if (deposit.progress() >= 1.0) {
                        complete(session);
                    }
                }
            } else {
                session.invalidTicks += PERIOD_TICKS;
                if (session.invalidTicks > s.lostTargetGraceTicks) {
                    end(session);
                }
            }
        }

        if (s.bossbar && counter % 2 == 0) {
            for (Player player : Bukkit.getOnlinePlayers()) {
                updateHud(player, s);
            }
        }
    }

    private boolean isValid(Session session, Settings s, int nowTick) {
        Player player = session.player;
        Deposit deposit = session.deposit;

        if (!player.getWorld().equals(deposit.world())) {
            return false;
        }
        if (player.getInventory().getHeldItemSlot() != session.slot) {
            return false;
        }
        double reach = s.reach + 0.5;
        double dx = deposit.x() + 0.5 - player.getEyeLocation().getX();
        double dy = deposit.y() + 0.5 - player.getEyeLocation().getY();
        double dz = deposit.z() + 0.5 - player.getEyeLocation().getZ();
        if (dx * dx + dy * dy + dz * dz > reach * reach) {
            return false;
        }
        boolean bedrock = plugin.floodgate().isBedrock(player);
        boolean needSwing = bedrock ? s.requireSwingBedrock : s.requireSwing;
        if (needSwing && nowTick - session.lastSwingTick > s.swingTimeoutTicks) {
            return false;
        }
        Block target = player.getTargetBlockExact(s.reach);
        return target != null && target.getX() == deposit.x() && target.getY() == deposit.y()
                && target.getZ() == deposit.z();
    }

    private void complete(Session session) {
        Deposit deposit = session.deposit;
        Player player = session.player;
        if (deposit.removed() || deposit.state() == Deposit.State.DEPLETED) {
            end(session);
            return;
        }

        // El estado se marca ANTES de entregar nada: es lo que impide cobrar el botín dos veces.
        deposit.setState(Deposit.State.DEPLETED);
        DropManager.Reward reward = plugin.drops().roll(deposit.family(), deposit.rarity());

        end(session);
        plugin.deposits().consume(deposit);

        if (reward != null) {
            plugin.drops().give(player, reward);
        } else {
            player.sendActionBar(plugin.lang().component("mining-empty"));
        }
    }

    private void end(Session session) {
        sessions.remove(session.player.getUniqueId(), session);
        Deposit deposit = session.deposit;
        if (!session.locked && !deposit.removed() && deposit.state() != Deposit.State.DEPLETED) {
            deposit.setState(Deposit.State.ACTIVE);
            deposit.setOwner(null);
            deposit.setLastTouchedMs(System.currentTimeMillis());
        }
        if (session.fatigueApplied) {
            session.player.removePotionEffect(PotionEffectType.MINING_FATIGUE);
            session.fatigueApplied = false;
        }
    }

    private void applyFatigue(Session session) {
        int amplifier = plugin.config().settings().fatigueAmplifier;
        session.player.addPotionEffect(new PotionEffect(PotionEffectType.MINING_FATIGUE, 40, amplifier, true, false, false));
        session.fatigueApplied = true;
    }

    // ------------------------------------------------------------------ BossBar

    private void updateHud(Player player, Settings s) {
        UUID uuid = player.getUniqueId();
        Session session = sessions.get(uuid);
        Deposit target = session != null ? session.deposit : nearest(player, s.bossbarRange);
        Hud hud = huds.get(uuid);

        if (target == null) {
            if (hud != null && hud.shown) {
                player.hideBossBar(hud.bar);
                hud.shown = false;
            }
            return;
        }
        if (hud == null) {
            hud = new Hud();
            huds.put(uuid, hud);
        }

        boolean locked = session != null
                ? session.locked
                : plugin.pickaxes().levelOf(player.getInventory().getItemInMainHand()) < target.family().requiredPickaxeLevel();
        boolean mining = session != null && !session.locked;
        float progress = mining ? (float) Math.max(0.0, Math.min(1.0, target.progress())) : 0f;
        int percent = (int) (progress * 100);

        String messageKey = mining ? "bossbar-mining" : (locked ? "bossbar-locked" : "bossbar-idle");
        String key = target.key() + "|" + messageKey + "|" + (mining ? percent : 0);
        if (!key.equals(hud.lastKey)) {
            Rarity rarity = target.rarity();
            hud.bar.name(plugin.lang().component(messageKey,
                    "color", rarity.color().asHexString(),
                    "rarity", plugin.mineralItems().rarityName(rarity),
                    "family", target.family().displayName(),
                    "level", String.valueOf(target.family().requiredPickaxeLevel()),
                    "percent", String.valueOf(percent)));
            hud.bar.color(barColor(rarity));
            hud.lastKey = key;
        }
        hud.bar.progress(progress);
        if (!hud.shown) {
            player.showBossBar(hud.bar);
            hud.shown = true;
        }
    }

    private Deposit nearest(Player player, double range) {
        double rangeSq = range * range;
        double best = Double.MAX_VALUE;
        Deposit found = null;
        var location = player.getLocation();
        for (Deposit deposit : plugin.deposits().all()) {
            if (!deposit.world().equals(player.getWorld())) {
                continue;
            }
            double dx = deposit.x() + 0.5 - location.getX();
            double dy = deposit.y() + 0.5 - location.getY();
            double dz = deposit.z() + 0.5 - location.getZ();
            double distanceSq = dx * dx + dy * dy + dz * dz;
            if (distanceSq <= rangeSq && distanceSq < best) {
                best = distanceSq;
                found = deposit;
            }
        }
        return found;
    }

    private static BossBar.Color barColor(Rarity rarity) {
        return switch (rarity) {
            case COMMON -> BossBar.Color.YELLOW;
            case UNCOMMON, RELIC -> BossBar.Color.BLUE;
            case RARE -> BossBar.Color.GREEN;
            case EPIC -> BossBar.Color.PURPLE;
            case LEGENDARY, MYTHIC -> BossBar.Color.RED;
            case EXOTIC -> BossBar.Color.PINK;
            case DIVINE -> BossBar.Color.WHITE;
        };
    }
}
