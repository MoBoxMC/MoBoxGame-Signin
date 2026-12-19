package org.moboxmc.MoBoxGame.Signin.Service;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.moboxmc.MoBoxGame.Signin.Config.MessageBundle;
import org.moboxmc.MoBoxGame.Signin.Config.RewardDefinition;
import org.moboxmc.MoBoxGame.Signin.Config.RewardItemDefinition;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRecord;
import org.moboxmc.MoBoxGame.Signin.Integration.RuntimeBridge;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimGrant;
import org.moboxmc.MoBoxGame.Signin.Util.RewardSummaryUtil;
import org.moboxmc.MoBoxGame.Signin.Util.TextUtil;

import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 在主线程发放签到物品并由控制台执行奖励命令。
 */
public final class RewardDeliveryService {
    private final RuntimeBridge runtimeBridge;

    public RewardDeliveryService(RuntimeBridge runtimeBridge) {
        if (runtimeBridge == null) {
            throw new IllegalArgumentException("日志桥接不能为空");
        }
        this.runtimeBridge = runtimeBridge;
    }

    public boolean deliver(Player player,SigninRecord record,ClaimGrant grant,SigninSettings settings,
                           MessageBundle messages) {
        if (player == null || grant == null || grant.getReward() == null) {
            return false;
        }
        RewardDefinition reward = grant.getReward();
        Map<String,Object> placeholders = createPlaceholders(player,record,grant,settings,messages);
        boolean success = true;
        List<RewardItemDefinition> items = reward.getItems();
        for (int i = 0; i < items.size(); i++) {
            try {
                grantItems(player,items.get(i));
            } catch (RuntimeException e) {
                success = false;
                runtimeBridge.error("发放签到物品异常：player=" + player.getName()
                        + " reward=" + reward.getKey(),e);
            }
        }
        if (!dispatchCommands(player,reward.getCommands(),placeholders,false)) {
            success = false;
        }
        if (!dispatchCommands(player,reward.getEconomyCommands(),placeholders,true)) {
            success = false;
        }
        return success;
    }

    public Map<String,Object> createPlaceholders(Player player,SigninRecord record,ClaimGrant grant,
                                                  SigninSettings settings,MessageBundle messages) {
        Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
        int streak = record == null ? 0 : record.getStreakDays();
        int total = record == null ? 0 : record.getTotalDays();
        int cycleLength = settings == null ? 1 : Math.max(1,settings.getRewards().getCycleLength());
        int cycle = streak <= 0 ? 1 : ((streak - 1) / cycleLength) + 1;
        int cycleDay = streak <= 0 ? 1 : ((streak - 1) % cycleLength) + 1;
        placeholders.put("player",player == null ? "" : player.getName());
        placeholders.put("uuid",player == null ? "" : player.getUniqueId().toString());
        placeholders.put("streak",String.valueOf(streak));
        placeholders.put("total",String.valueOf(total));
        placeholders.put("day",String.valueOf(grant == null ? 1 : grant.getDay()));
        placeholders.put("cycle_day",String.valueOf(cycleDay));
        placeholders.put("cycle",String.valueOf(cycle));
        placeholders.put("date",record == null || record.getLastSigninDate() == null
                ? "" : record.getLastSigninDate().toString());
        String rewardName = grant == null || grant.getReward() == null
                ? "" : TextUtil.color(grant.getReward().getDisplayName());
        placeholders.put("reward",rewardName);
        placeholders.put("reward_name",rewardName);
        placeholders.put("reward_summary",grant == null ? ""
                : RewardSummaryUtil.summarize(grant.getReward(),messages));
        return placeholders;
    }

    private void grantItems(Player player,RewardItemDefinition definition) {
        Material material = definition.getMaterial();
        int remaining = definition.getAmount();
        int maxStack = Math.max(1,material.getMaxStackSize());
        while (remaining > 0) {
            int stackAmount = Math.min(remaining,maxStack);
            ItemStack stack = buildItem(definition,stackAmount);
            Map<Integer,ItemStack> leftovers = player.getInventory().addItem(stack);
            if (leftovers != null && !leftovers.isEmpty()) {
                for (ItemStack leftover : leftovers.values()) {
                    if (leftover != null && leftover.getAmount() > 0) {
                        player.getWorld().dropItemNaturally(player.getLocation(),leftover);
                    }
                }
            }
            remaining -= stackAmount;
        }
    }

    private ItemStack buildItem(RewardItemDefinition definition,int amount) {
        ItemStack item = new ItemStack(definition.getMaterial(),amount);
        ItemMeta meta = item.getItemMeta();
        if (meta == null) {
            return item;
        }
        if (definition.getDisplayName() != null && !definition.getDisplayName().trim().isEmpty()) {
            meta.setDisplayName(TextUtil.color(definition.getDisplayName()));
        }
        if (!definition.getLore().isEmpty()) {
            meta.setLore(TextUtil.colorList(definition.getLore()));
        }
        for (Map.Entry<String,Integer> entry : definition.getEnchantments().entrySet()) {
            Enchantment enchantment = resolveEnchantment(entry.getKey());
            if (enchantment == null) {
                runtimeBridge.warn("签到奖励物品忽略未知附魔：" + entry.getKey());
                continue;
            }
            meta.addEnchant(enchantment,entry.getValue().intValue(),true);
        }
        applyUnbreakable(meta,definition.isUnbreakable());
        if (definition.isGlow()) {
            Enchantment glow = resolveEnchantment("minecraft:unbreaking");
            if (glow != null) {
                try {
                    meta.addEnchant(glow,1,true);
                } catch (IllegalArgumentException ignored) {
                    //不支持附魔的物品仅隐藏提示，不影响发放
                }
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
            }
        }
        item.setItemMeta(meta);
        return item;
    }

    private void applyUnbreakable(ItemMeta meta,boolean unbreakable) {
        try {
            Method method = ItemMeta.class.getMethod("setUnbreakable",boolean.class);
            method.invoke(meta,Boolean.valueOf(unbreakable));
        } catch (Throwable throwable) {
            if (unbreakable) {
                runtimeBridge.warn("当前服务端不支持 ItemMeta#setUnbreakable，物品保持普通耐久");
            }
        }
    }

    private static Enchantment resolveEnchantment(String key) {
        if (key == null || key.trim().isEmpty()) {
            return null;
        }
        String normalized = key.trim().toLowerCase(java.util.Locale.ROOT);
        if (!normalized.contains(":")) {
            normalized = "minecraft:" + normalized;
        }
        try {
            Class<?> namespacedKeyClass = Class.forName("org.bukkit.NamespacedKey");
            Method fromString = namespacedKeyClass.getMethod("fromString",String.class);
            Object namespacedKey = fromString.invoke(null,normalized);
            if (namespacedKey != null) {
                Method getByKey = Enchantment.class.getMethod("getByKey",namespacedKeyClass);
                Object enchantment = getByKey.invoke(null,namespacedKey);
                if (enchantment instanceof Enchantment) {
                    return (Enchantment) enchantment;
                }
            }
        } catch (Throwable ignored) {
            //1.8.8 没有 NamespacedKey，回退到稳定旧名称。
        }
        String legacyName = normalized.substring(normalized.indexOf(':') + 1)
                .replace('-','_').toUpperCase(java.util.Locale.ROOT);
        return Enchantment.getByName(legacyName);
    }

    private boolean dispatchCommands(Player player,List<String> source,Map<String,Object> placeholders,
                                     boolean economy) {
        boolean success = true;
        for (int i = 0; i < source.size(); i++) {
            String command = source.get(i);
            if (command == null || command.trim().isEmpty()) {
                continue;
            }
            String prepared = prepareCommand(command,placeholders);
            if (prepared.isEmpty()) {
                continue;
            }
            try {
                if (!Bukkit.dispatchCommand(Bukkit.getConsoleSender(),prepared)) {
                    success = false;
                    runtimeBridge.warn("签到奖励" + (economy ? "经济" : "") + "命令返回失败：player="
                            + player.getName() + " command=/" + prepared);
                }
            } catch (Exception e) {
                success = false;
                runtimeBridge.error("执行签到奖励" + (economy ? "经济" : "") + "命令异常：player="
                        + player.getName() + " command=/" + prepared,e);
            }
        }
        return success;
    }

    private static String prepareCommand(String raw,Map<String,Object> placeholders) {
        String command = raw.trim();
        if (command.startsWith("/")) {
            command = command.substring(1);
        }
        command = command.replace('\r',' ').replace('\n',' ');
        if (placeholders != null) {
            for (Map.Entry<String,Object> entry : placeholders.entrySet()) {
                String value = entry.getValue() == null ? "" : String.valueOf(entry.getValue());
                command = command.replace("{" + entry.getKey() + "}",value);
            }
        }
        String[] lines = command.split("[\\r\\n]+");
        List<String> cleaned = new ArrayList<String>();
        for (int i = 0; i < lines.length; i++) {
            String line = lines[i].trim();
            if (!line.isEmpty()) {
                cleaned.add(line);
            }
        }
        if (cleaned.isEmpty()) {
            return "";
        }
        return cleaned.get(0);
    }
}
