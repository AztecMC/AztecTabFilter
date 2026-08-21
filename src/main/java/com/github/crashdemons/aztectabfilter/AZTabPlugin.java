package com.github.crashdemons.aztectabfilter;

import com.github.crashdemons.aztectabfilter.filters.FilterArgs;
import com.github.crashdemons.aztectabfilter.filters.FilterSet;
import org.bukkit.ChatColor;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.PluginCommand;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerCommandSendEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.server.TabCompleteEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
/**
 *
 * @author crash
 */
public class AZTabPlugin extends JavaPlugin implements Listener {

    private static final String BLOCK_ARGUMENT_COMPLETION_COMMANDS = "block-argument-completion-commands";
    private static final List<String> DEFAULT_BLOCKED_ARGUMENT_COMPLETION_COMMANDS = Collections.unmodifiableList(Arrays.asList(
            "help", "ehelp", "essentials:help", "essentials:ehelp",
            "powertool", "epowertool", "pt", "ept",
            "essentials:powertool", "essentials:epowertool", "essentials:pt", "essentials:ept",
            "essentials", "eessentials", "ess", "eess", "essversion",
            "essentials:essentials", "essentials:eessentials", "essentials:ess",
            "essentials:eess", "essentials:essversion"
    ));

    //internal variables
    private final FilterSet filters;

    //runtime behavior variables
    public volatile boolean loaded = false;
    private volatile boolean ready = false;

    private boolean kickEarlyJoins = true;
    private String kickMessage = "The server is still loading - check back in a moment!";

    private boolean blockCommands = false;
    private String blockMessage = "You are not allowed to use that command!";
    private volatile Set<String> blockedArgumentCompletionCommands = Collections.emptySet();

    private boolean dumpFiltering = false;

    public AZTabPlugin() {
        filters = new FilterSet(this);
    }

    private void log(String s) {
        getLogger().info(s);
    }

    private void loadConfig() {
        saveDefaultConfig();//fails silently if config exists
        reloadConfig();

        filters.load(getConfig());
        kickEarlyJoins = getConfig().getBoolean("kick-early-joins");
        kickMessage = getConfig().getString("kick-message");

        blockCommands = getConfig().getBoolean("block-commands");
        String str = getConfig().getString("block-message");
        if (str != null) {
            blockMessage = ChatColor.translateAlternateColorCodes('&', str);
        }

        List<String> configuredArgumentBlocks = getConfig().contains(BLOCK_ARGUMENT_COMPLETION_COMMANDS, true)
                ? getConfig().getStringList(BLOCK_ARGUMENT_COMPLETION_COMMANDS)
                : DEFAULT_BLOCKED_ARGUMENT_COMPLETION_COMMANDS;
        Set<String> normalizedArgumentBlocks = new HashSet<>();
        for (String entry : configuredArgumentBlocks) {
            String normalized = normalizeConfiguredCommand(entry);
            if (normalized != null) {
                normalizedArgumentBlocks.add(normalized);
            } else {
                getLogger().warning("Ignoring invalid entry in " + BLOCK_ARGUMENT_COMPLETION_COMMANDS + ": " + entry);
            }
        }
        blockedArgumentCompletionCommands = Collections.unmodifiableSet(normalizedArgumentBlocks);
    }

    // Fired when plugin is disabled
    @Override
    public void onDisable() {
        log("Disabling...");

        loaded = false;
        log("Disabed.");
    }

    @Override
    public void onLoad() {
        log("Loading... v" + this.getDescription().getVersion());
        loadConfig();
        loaded = true;
        log("Loaded config.");
    }

    @Override
    public void onEnable() {
        log("Enabling... v" + this.getDescription().getVersion());
        getServer().getPluginManager().registerEvents(this, this);
        loaded = true;
        ready = true;
        log("Enabled.");
    }

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!loaded) {
            return true;
        }
        String command = cmd.getName();
        if (command.equalsIgnoreCase("aztabreload")) {
            if (!sender.hasPermission("aztectabfilter.reload")) {
                sender.sendMessage("You don't have permission to do this.");
                return true;
            }
            loadConfig();
            sender.sendMessage("[AZTab] Config reloaded.");
            return true;
        }else if (command.equalsIgnoreCase("aztabdump")) {
            if (!sender.hasPermission("aztectabfilter.dump")) {
                sender.sendMessage("You don't have permission to do this.");
                return true;
            }
            dumpFiltering = !dumpFiltering;
            String dumpResult = dumpFiltering? "Enabled" : "Disabled";
            sender.sendMessage("[AZTab] Console Filter Logging: "+dumpResult);
            return true;
        }
        return false;
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onCommandSuggestion(PlayerCommandSendEvent event) {
        if(event.isAsynchronous()){
            return;
        }
        Player player = event.getPlayer();
        if (player.hasPermission("aztectabfilter.bypass")) {
            if(dumpFiltering) getLogger().info(player.getName()+" bypassed filtering by permission.");
            return;
        }
        if(!ready){
            if(dumpFiltering) getLogger().info(player.getName()+" denied suggestions - plugin not ready.");
            event.getCommands().clear();
            return;
        }
        if (!player.hasPermission("aztectabfilter.suggest")) {
            if(dumpFiltering) getLogger().info(player.getName()+" denied suggestions by permission.");
            event.getCommands().clear();
        } else {
            if(dumpFiltering) getLogger().info(player.getName()+" commands,  pre-filter: "+event.getCommands());
            event.getCommands().removeIf(entry -> !filters.filter(new FilterArgs(player, entry)).isAllowed);
            if(dumpFiltering) getLogger().info(player.getName()+" commands, post-filter: "+event.getCommands());
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = false)
    public void onArgumentTabComplete(TabCompleteEvent event) {
        if (!(event.getSender() instanceof Player)) {
            return;
        }

        Player player = (Player) event.getSender();
        if (player.hasPermission("aztectabfilter.bypass")) {
            if (dumpFiltering) getLogger().info(player.getName()+" bypassed argument-completion filtering by permission.");
            return;
        }

        String commandLabel = getArgumentCommandLabel(event.getBuffer());
        if (commandLabel == null || !isArgumentCompletionBlocked(commandLabel)) {
            return;
        }

        event.setCompletions(Collections.emptyList());
        event.setCancelled(true);
        if (dumpFiltering) getLogger().info(player.getName()+" denied argument completions for command: "+commandLabel);
    }

    private static String getArgumentCommandLabel(String buffer) {
        int commandStart = buffer.startsWith("/") ? 1 : 0;
        for (int i = commandStart; i < buffer.length(); i++) {
            if (Character.isWhitespace(buffer.charAt(i))) {
                if (i == commandStart) {
                    return null;
                }
                return buffer.substring(commandStart, i).toLowerCase(Locale.ROOT);
            }
        }
        return null;
    }

    private boolean isArgumentCompletionBlocked(String commandLabel) {
        Set<String> blockedCommands = blockedArgumentCompletionCommands;
        if (blockedCommands.contains(commandLabel)) {
            return true;
        }

        int namespaceSeparator = commandLabel.indexOf(':');
        String unnamespacedLabel = namespaceSeparator == -1
                ? commandLabel
                : commandLabel.substring(namespaceSeparator + 1);
        if (blockedCommands.contains(unnamespacedLabel)) {
            return true;
        }

        PluginCommand resolvedCommand = getServer().getPluginCommand(commandLabel);
        if (resolvedCommand == null && !unnamespacedLabel.equals(commandLabel)) {
            resolvedCommand = getServer().getPluginCommand(unnamespacedLabel);
        }
        return resolvedCommand != null
                && blockedCommands.contains(resolvedCommand.getName().toLowerCase(Locale.ROOT));
    }

    private static String normalizeConfiguredCommand(String entry) {
        if (entry == null) {
            return null;
        }

        String normalized = entry.trim();
        if (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        if (normalized.isEmpty()) {
            return null;
        }
        for (int i = 0; i < normalized.length(); i++) {
            if (Character.isWhitespace(normalized.charAt(i))) {
                return null;
            }
        }
        return normalized.toLowerCase(Locale.ROOT);
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onPlayerLogin(PlayerLoginEvent event) {
        if (!loaded) {
            return;
        }
        if (!ready) {
            if (kickEarlyJoins) {
                event.setKickMessage(kickMessage);
                event.setResult(PlayerLoginEvent.Result.KICK_OTHER);
            }
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPlayerCommandPreProcess(PlayerCommandPreprocessEvent event) {
        if (!blockCommands) {
            return;
        }

        Player player = event.getPlayer();
        if (player.hasPermission("aztectabfilter.bypass")) {
            if(dumpFiltering) getLogger().info(player.getName()+" bypassed command filtering by permission.");
            return;
        }

        int space = event.getMessage().indexOf(" ");
        String command;
        if (space == -1) {
            command = event.getMessage().substring(1);
        } else {
            command = event.getMessage().substring(1, space);
        }

        if (!filters.filterBoolean(new FilterArgs(player, command.toLowerCase()))) {
            player.sendMessage(blockMessage);
            event.setCancelled(true);
        }
    }

}
