package org.moboxmc.MoBoxGame.Signin.Config;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一组签到奖励，可包含物品、控制台命令和可选经济命令。
 */
public final class RewardDefinition {
    private final String key;
    private final boolean enabled;
    private final String displayName;
    private final Material icon;
    private final List<RewardItemDefinition> items;
    private final List<String> commands;
    private final List<String> economyCommands;
    private final List<String> allCommands;
    private final String message;

    public RewardDefinition(String key,boolean enabled,String displayName,Material icon,
                            List<RewardItemDefinition> items,List<String> commands,
                            List<String> economyCommands,String message) {
        this.key = key == null ? "" : key;
        this.enabled = enabled;
        this.displayName = displayName == null || displayName.trim().isEmpty() ? this.key : displayName;
        this.icon = icon;
        this.items = Collections.unmodifiableList(new ArrayList<RewardItemDefinition>(
                items == null ? Collections.<RewardItemDefinition>emptyList() : items));
        this.commands = Collections.unmodifiableList(new ArrayList<String>(
                commands == null ? Collections.<String>emptyList() : commands));
        this.economyCommands = Collections.unmodifiableList(new ArrayList<String>(
                economyCommands == null ? Collections.<String>emptyList() : economyCommands));
        List<String> combined = new ArrayList<String>(this.commands.size() + this.economyCommands.size());
        combined.addAll(this.commands);
        combined.addAll(this.economyCommands);
        this.allCommands = Collections.unmodifiableList(combined);
        this.message = message == null ? "" : message;
    }

    public String getKey() {
        return key;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Material getIcon() {
        return icon;
    }

    public List<RewardItemDefinition> getItems() {
        return items;
    }

    public List<String> getCommands() {
        return commands;
    }

    public List<String> getEconomyCommands() {
        return economyCommands;
    }

    public List<String> getAllCommands() {
        return allCommands;
    }

    public String getMessage() {
        return message;
    }
}
