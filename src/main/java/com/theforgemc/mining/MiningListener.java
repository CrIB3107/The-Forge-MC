package com.theforgemc.mining;

import com.theforgemc.TheForgeMCPlugin;
import com.theforgemc.ore.Deposit;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageAbortEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPistonExtendEvent;
import org.bukkit.event.block.BlockPistonRetractEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerAnimationEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;

/** Eventos de Bukkit que alimentan la generación de yacimientos y las sesiones de minería. */
public final class MiningListener implements Listener {

    private final TheForgeMCPlugin plugin;

    public MiningListener(TheForgeMCPlugin plugin) {
        this.plugin = plugin;
    }

    // ---------------------------------------------------------------- aparición de yacimientos

    /** Un yacimiento nunca se rompe de la forma vanilla: se extrae con la sesión de minería. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBreakDeposit(BlockBreakEvent event) {
        if (plugin.deposits().isDeposit(event.getBlock())) {
            event.setCancelled(true);
        }
    }

    /** Al minar un bloque normal hay una probabilidad de que aparezca un yacimiento cerca. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakSpawn(BlockBreakEvent event) {
        Player player = event.getPlayer();
        if (player.getGameMode() != GameMode.SURVIVAL) {
            return;
        }
        plugin.deposits().trySpawnNear(player, event.getBlock());
    }

    // ---------------------------------------------------------------- sesiones de minería

    @EventHandler(priority = EventPriority.NORMAL, ignoreCancelled = true)
    public void onDamage(BlockDamageEvent event) {
        Deposit deposit = plugin.deposits().get(event.getBlock());
        if (deposit != null) {
            plugin.mining().startSession(event.getPlayer(), deposit);
        }
    }

    @EventHandler
    public void onAbort(BlockDamageAbortEvent event) {
        plugin.mining().onAbort(event.getPlayer(), event.getBlock());
    }

    @EventHandler
    public void onSwing(PlayerAnimationEvent event) {
        plugin.mining().onSwing(event.getPlayer());
    }

    @EventHandler
    public void onHeld(PlayerItemHeldEvent event) {
        plugin.mining().endSession(event.getPlayer());
    }

    @EventHandler
    public void onSwap(PlayerSwapHandItemsEvent event) {
        plugin.mining().endSession(event.getPlayer());
    }

    @EventHandler
    public void onQuit(PlayerQuitEvent event) {
        plugin.mining().onQuit(event.getPlayer());
    }

    @EventHandler
    public void onDeath(PlayerDeathEvent event) {
        plugin.mining().endSession(event.getEntity());
    }

    @EventHandler
    public void onWorldChange(PlayerChangedWorldEvent event) {
        plugin.mining().endSession(event.getPlayer());
    }

    // ---------------------------------------------------------------- protección de los yacimientos

    @EventHandler(ignoreCancelled = true)
    public void onEntityExplode(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> plugin.deposits().isDeposit(block));
    }

    @EventHandler(ignoreCancelled = true)
    public void onBlockExplode(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> plugin.deposits().isDeposit(block));
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonExtend(BlockPistonExtendEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> plugin.deposits().isDeposit(block))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onPistonRetract(BlockPistonRetractEvent event) {
        if (event.getBlocks().stream().anyMatch(block -> plugin.deposits().isDeposit(block))) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onEntityChangeBlock(EntityChangeBlockEvent event) {
        if (plugin.deposits().isDeposit(event.getBlock())) {
            event.setCancelled(true);
        }
    }
}
