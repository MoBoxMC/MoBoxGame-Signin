package org.moboxmc.MoBoxGame.Signin.Config;

import org.bukkit.Material;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 单个奖励物品定义。
 */
public final class RewardItemDefinition {
    private final Material material;
    private final int amount;
    private final String displayName;
    private final List<String> lore;
    private final Map<String,Integer> enchantments;
    private final boolean unbreakable;
    private final boolean glow;

    public RewardItemDefinition(Material material,int amount,String displayName,List<String> lore,
                                Map<String,Integer> enchantments,boolean unbreakable,boolean glow) {
        if (material == null) {
            throw new IllegalArgumentException("物品材质不能为空");
        }
        if (amount <= 0) {
            throw new IllegalArgumentException("物品数量必须大于 0");
        }
        this.material = material;
        this.amount = amount;
        this.displayName = displayName;
        this.lore = Collections.unmodifiableList(new ArrayList<String>(
                lore == null ? Collections.<String>emptyList() : lore));
        this.enchantments = Collections.unmodifiableMap(new LinkedHashMap<String,Integer>(
                enchantments == null ? Collections.<String,Integer>emptyMap() : enchantments));
        this.unbreakable = unbreakable;
        this.glow = glow;
    }

    public Material getMaterial() {
        return material;
    }

    public int getAmount() {
        return amount;
    }

    public String getDisplayName() {
        return displayName;
    }

    public List<String> getLore() {
        return lore;
    }

    public Map<String,Integer> getEnchantments() {
        return enchantments;
    }

    public boolean isUnbreakable() {
        return unbreakable;
    }

    public boolean isGlow() {
        return glow;
    }
}
