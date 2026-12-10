package com.rolix.guard;

import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.ServerCommandEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class RolixGuard extends JavaPlugin implements Listener {

    private static final String PREFIX = ChatColor.DARK_RED + "[RolixGUARD] " + ChatColor.RED;

    // Commands that always switch to creative
    private static final Set<String> CREATIVE_COMMANDS = new HashSet<>(Arrays.asList(
            "gmc", "egmc", "creative", "ecreative"));

    // Commands that take a gamemode argument
    private static final Set<String> GAMEMODE_COMMANDS = new HashSet<>(Arrays.asList(
            "gamemode", "gm", "egamemode", "egm", "gmode", "defaultgamemode"));

    // Arguments that mean creative mode
    private static final Set<String> CREATIVE_ARGS = new HashSet<>(Arrays.asList(
            "creative", "c", "1"));

    @Override
    public void onEnable() {
        getServer().getPluginManager().registerEvents(this, this);
        for (Player p : getServer().getOnlinePlayers()) {
            if (p.getGameMode() == GameMode.CREATIVE) {
                p.setGameMode(GameMode.SURVIVAL);
            }
        }
        getLogger().info("RolixGUARD enabled - no command blocks, no creative mode.");
    }

    // ---------- Command blocks ----------

    private static boolean isCommandBlock(Material m) {
        return m != null && m.name().contains("COMMAND_BLOCK");
    }

    private void warnBlock(Player p) {
        p.sendMessage(PREFIX + "You are not allowed to place command blocks on this server!");
        getLogger().warning(p.getName() + " tried to place a command block in "
                + p.getWorld().getName() + " (OP: " + p.isOp() + ")");
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlace(BlockPlaceEvent e) {
        if (isCommandBlock(e.getBlockPlaced().getType())
                || isCommandBlock(e.getItemInHand().getType())) {
            e.setCancelled(true);
            e.setBuild(false);
            warnBlock(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onInteract(PlayerInteractEvent e) {
        if (e.getAction() != Action.RIGHT_CLICK_BLOCK) {
            return;
        }
        ItemStack item = e.getItem();
        if (item != null && isCommandBlock(item.getType())) {
            e.setUseItemInHand(Event.Result.DENY);
            e.setCancelled(true);
            warnBlock(e.getPlayer());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onSpawn(EntitySpawnEvent e) {
        if (e.getEntityType().name().contains("COMMAND_BLOCK")) {
            e.setCancelled(true);
        }
    }

    private boolean setsCommandBlock(String raw) {
        String s = raw.toLowerCase().replace("minecraft:", "");
        if (!s.contains("command_block")) {
            return false;
        }
        String c = s.startsWith("/") ? s.substring(1) : s;
        return c.startsWith("setblock") || c.startsWith("fill") || c.startsWith("clone")
                || c.startsWith("place") || c.startsWith("execute") || c.startsWith("summon")
                || c.startsWith("data") || c.startsWith("/") || c.startsWith("we ")
                || c.startsWith("set ") || c.startsWith("replace") || c.startsWith("fawe")
                || c.startsWith("worldedit");
    }

    // ---------- Creative mode ----------

    private boolean isCreativeCommand(String raw) {
        String s = raw.trim().toLowerCase();
        if (s.startsWith("/")) {
            s = s.substring(1);
        }
        String[] parts = s.split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            return false;
        }
        String cmd = parts[0];
        int colon = cmd.indexOf(':');
        if (colon >= 0) {
            cmd = cmd.substring(colon + 1); // strips minecraft: / essentials: etc.
        }
        if (CREATIVE_COMMANDS.contains(cmd)) {
            return true;
        }
        if (GAMEMODE_COMMANDS.contains(cmd)) {
            for (int i = 1; i < parts.length; i++) {
                if (CREATIVE_ARGS.contains(parts[i])) {
                    return true;
                }
            }
        }
        return false;
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onPlayerCommand(PlayerCommandPreprocessEvent e) {
        Player p = e.getPlayer();
        if (isCreativeCommand(e.getMessage())) {
            e.setCancelled(true);
            p.sendMessage(PREFIX + "You do not have access to creative mode.");
            getLogger().warning(p.getName() + " tried to use creative mode: " + e.getMessage()
                    + " (OP: " + p.isOp() + ")");
            return;
        }
        if (setsCommandBlock(e.getMessage())) {
            e.setCancelled(true);
            p.sendMessage(PREFIX + "Commands that use command blocks are not allowed!");
        }
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onServerCommand(ServerCommandEvent e) {
        if (isCreativeCommand(e.getCommand()) || setsCommandBlock(e.getCommand())) {
            e.setCancelled(true);
            getLogger().warning("Blocked command: " + e.getCommand());
        }
    }

    // Safety net: catches every other way of entering creative (gmt, execute, other plugins...)
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGameModeChange(PlayerGameModeChangeEvent e) {
        if (e.getNewGameMode() == GameMode.CREATIVE) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(PREFIX + "You do not have access to creative mode.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE) {
            p.setGameMode(GameMode.SURVIVAL);
            p.sendMessage(PREFIX + "Creative mode is disabled. You were set to survival.");
        }
    }
}
