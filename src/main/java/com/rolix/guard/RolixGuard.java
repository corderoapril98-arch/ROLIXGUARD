package com.rolix.guard;

import org.bukkit.ChatColor;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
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

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

public class RolixGuard extends JavaPlugin implements Listener {

    private static final String PREFIX = ChatColor.DARK_RED + "[RolixGUARD] " + ChatColor.RED;

    private static final Set<String> CREATIVE_COMMANDS = new HashSet<>(Arrays.asList(
            "gmc", "egmc", "creative", "ecreative"));

    private static final Set<String> GAMEMODE_COMMANDS = new HashSet<>(Arrays.asList(
            "gamemode", "gm", "egamemode", "egm", "gmode", "defaultgamemode"));

    private static final Set<String> CREATIVE_ARGS = new HashSet<>(Arrays.asList(
            "creative", "c", "1"));

    @Override
    public void onEnable() {
        saveDefaultConfig();
        getServer().getPluginManager().registerEvents(this, this);
        for (Player p : getServer().getOnlinePlayers()) {
            if (p.getGameMode() == GameMode.CREATIVE && !hasCreativeAccess(p)) {
                p.setGameMode(GameMode.SURVIVAL);
            }
        }
        getLogger().info("RolixGUARD enabled - no command blocks, creative mode restricted.");
    }

    // ---------- Access list ----------

    private boolean hasCreativeAccess(Player p) {
        return getConfig().getStringList("creative-allowed").contains(p.getUniqueId().toString());
    }

    private boolean isOwner(Player p) {
        return getConfig().getStringList("owners").contains(p.getUniqueId().toString());
    }

    private void setCreativeAccess(UUID id, boolean allowed) {
        List<String> list = new ArrayList<>(getConfig().getStringList("creative-allowed"));
        String s = id.toString();
        if (allowed && !list.contains(s)) {
            list.add(s);
        } else if (!allowed) {
            list.remove(s);
        }
        getConfig().set("creative-allowed", list);
        saveConfig();
    }

    // ---------- /lopr.command./gmc <true|false> [player] ----------

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (sender instanceof Player && !isOwner((Player) sender)) {
            sender.sendMessage(PREFIX + "You do not have access to this command.");
            return true;
        }
        if (args.length < 1 || !(args[0].equalsIgnoreCase("true") || args[0].equalsIgnoreCase("false"))) {
            sender.sendMessage(PREFIX + "Usage: /lopr.command./gmc <true|false> [player]");
            return true;
        }
        boolean allow = args[0].equalsIgnoreCase("true");

        Player target;
        if (args.length >= 2) {
            target = getServer().getPlayerExact(args[1]);
            if (target == null) {
                sender.sendMessage(PREFIX + "Player not found or not online: " + args[1]);
                return true;
            }
        } else if (sender instanceof Player) {
            target = (Player) sender;
        } else {
            sender.sendMessage(PREFIX + "Console usage: /lopr.command./gmc <true|false> <player>");
            return true;
        }

        setCreativeAccess(target.getUniqueId(), allow);
        if (allow) {
            sender.sendMessage(ChatColor.GREEN + "[RolixGUARD] " + target.getName()
                    + " now has creative access (/gmc enabled).");
            target.sendMessage(ChatColor.GREEN + "[RolixGUARD] You now have access to creative mode.");
        } else {
            sender.sendMessage(PREFIX + target.getName() + " no longer has creative access.");
            if (target.getGameMode() == GameMode.CREATIVE) {
                target.setGameMode(GameMode.SURVIVAL);
            }
            target.sendMessage(PREFIX + "Your creative access was removed.");
        }
        getLogger().info(sender.getName() + " set creative access for " + target.getName() + " to " + allow);
        return true;
    }

    // ---------- Restricted commands (/lp, /eco, /op, /deop ...) ----------

    private static final List<String> DEFAULT_BLOCKED = Arrays.asList(
            "lp", "luckperms", "eco", "economy", "eeco", "eeconomy", "op", "deop");

    private List<String> blockedCommands() {
        if (!getConfig().contains("blocked-commands")) {
            return DEFAULT_BLOCKED;
        }
        List<String> out = new ArrayList<>();
        for (String c : getConfig().getStringList("blocked-commands")) {
            out.add(c.toLowerCase().trim());
        }
        return out;
    }

    private boolean isRestricted(String raw, int depth) {
        String s = raw.trim().toLowerCase();
        if (s.startsWith("/")) {
            s = s.substring(1);
        }
        String[] parts = s.split("\\s+");
        if (parts.length == 0 || parts[0].isEmpty()) {
            return false;
        }
        String c = parts[0];
        int colon = c.indexOf(':');
        if (colon >= 0) {
            c = c.substring(colon + 1);
        }
        if (blockedCommands().contains(c)) {
            return true;
        }
        // /execute ... run <command>
        if (c.equals("execute") && depth < 5) {
            for (int i = 1; i < parts.length - 1; i++) {
                if (parts[i].equals("run")) {
                    StringBuilder inner = new StringBuilder();
                    for (int j = i + 1; j < parts.length; j++) {
                        inner.append(parts[j]).append(' ');
                    }
                    return isRestricted(inner.toString(), depth + 1);
                }
            }
        }
        return false;
    }

    // ---------- Command blocks (always blocked) ----------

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
        String c = parts[0];
        int colon = c.indexOf(':');
        if (colon >= 0) {
            c = c.substring(colon + 1);
        }
        if (CREATIVE_COMMANDS.contains(c)) {
            return true;
        }
        if (GAMEMODE_COMMANDS.contains(c)) {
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
        if (!isOwner(p) && isRestricted(e.getMessage(), 0)) {
            e.setCancelled(true);
            p.sendMessage(PREFIX + "You do not have access to this command.");
            getLogger().warning(p.getName() + " tried a restricted command: " + e.getMessage()
                    + " (OP: " + p.isOp() + ")");
            return;
        }
        if (isCreativeCommand(e.getMessage()) && !hasCreativeAccess(p)) {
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

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGameModeChange(PlayerGameModeChangeEvent e) {
        if (e.getNewGameMode() == GameMode.CREATIVE && !hasCreativeAccess(e.getPlayer())) {
            e.setCancelled(true);
            e.getPlayer().sendMessage(PREFIX + "You do not have access to creative mode.");
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent e) {
        Player p = e.getPlayer();
        if (p.getGameMode() == GameMode.CREATIVE && !hasCreativeAccess(p)) {
            p.setGameMode(GameMode.SURVIVAL);
            p.sendMessage(PREFIX + "Creative mode is disabled. You were set to survival.");
        }
    }
}
