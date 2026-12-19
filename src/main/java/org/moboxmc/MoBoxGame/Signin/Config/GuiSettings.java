package org.moboxmc.MoBoxGame.Signin.Config;

import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 签到菜单布局配置。
 *
 * 材质名称和 data 只保存原始配置，由 MoBoxGame-Menu 的 IconSpec/MaterialAdapter
 * 按当前服务端版本统一解析。
 */
public final class GuiSettings {
    private final int size;
    private final String title;
    private final boolean fillerEnabled;
    private final String fillerMaterialName;
    private final int fillerData;
    private final String fillerName;
    private final int statusSlot;
    private final int baseSlot;
    private final int streakSlot;
    private final int totalSlot;
    private final int claimSlot;
    private final int backSlot;
    private final List<Integer> cycleSlots;
    private final List<Integer> milestoneSlots;

    private GuiSettings(int size,String title,boolean fillerEnabled,String fillerMaterialName,
                        int fillerData,String fillerName,int statusSlot,int baseSlot,int streakSlot,
                        int totalSlot,int claimSlot,int backSlot,List<Integer> cycleSlots,
                        List<Integer> milestoneSlots) {
        this.size = size;
        this.title = title;
        this.fillerEnabled = fillerEnabled;
        this.fillerMaterialName = fillerMaterialName;
        this.fillerData = fillerData;
        this.fillerName = fillerName;
        this.statusSlot = statusSlot;
        this.baseSlot = baseSlot;
        this.streakSlot = streakSlot;
        this.totalSlot = totalSlot;
        this.claimSlot = claimSlot;
        this.backSlot = backSlot;
        this.cycleSlots = Collections.unmodifiableList(new ArrayList<Integer>(cycleSlots));
        this.milestoneSlots = Collections.unmodifiableList(new ArrayList<Integer>(milestoneSlots));
    }

    public static GuiSettings load(Configuration config,int cycleLength,int milestoneCount) {
        if (config == null) {
            throw new ConfigException("gui 配置不能为空");
        }
        ConfigurationSection gui = config.getConfigurationSection("gui");
        if (gui == null) {
            throw new ConfigException("缺少 gui 配置节");
        }
        int size = gui.getInt("size",54);
        if (size != 27 && size != 54) {
            throw new ConfigException("gui.size 只允许 27 或 54，当前为 " + size);
        }
        String title = gui.getString("title","&b每日签到 &8- &f{player}");
        if (title == null || title.trim().isEmpty()) {
            throw new ConfigException("gui.title 不能为空");
        }

        ConfigurationSection filler = gui.getConfigurationSection("filler");
        boolean fillerEnabled = filler != null && filler.getBoolean("enabled",true);
        String fillerMaterialName = "STAINED_GLASS_PANE";
        int fillerData = 7;
        String fillerName = " ";
        if (filler != null) {
            fillerMaterialName = readMaterialName(filler.getString("material","STAINED_GLASS_PANE"),
                    "gui.filler.material");
            fillerData = readData(filler.get("data"),7,"gui.filler.data");
            fillerName = filler.getString("name"," ");
            if (fillerName == null) {
                fillerName = " ";
            }
        }

        ConfigurationSection slots = gui.getConfigurationSection("slots");
        if (slots == null) {
            throw new ConfigException("缺少 gui.slots 配置节");
        }
        int statusSlot = readSlot(slots,"status",size);
        int baseSlot = readSlot(slots,"base",size);
        int streakSlot = readSlot(slots,"streak",size);
        int totalSlot = readSlot(slots,"total",size);
        int claimSlot = readSlot(slots,"claim-button",size);
        int backSlot = readOptionalSlot(slots,"back-button",size,-1);
        List<Integer> cycleSlots = readSlotList(slots,"cycle",size);
        List<Integer> milestoneSlots = readSlotList(slots,"milestones",size);
        if (cycleSlots.size() < cycleLength) {
            throw new ConfigException("gui.slots.cycle 至少需要 " + cycleLength + " 个槽位，当前只有 "
                    + cycleSlots.size() + " 个");
        }
        if (milestoneSlots.size() < milestoneCount) {
            throw new ConfigException("gui.slots.milestones 至少需要 " + milestoneCount + " 个槽位，当前只有 "
                    + milestoneSlots.size() + " 个");
        }

        Set<Integer> used = new HashSet<Integer>();
        registerSlot(used,statusSlot,"gui.slots.status");
        registerSlot(used,baseSlot,"gui.slots.base");
        registerSlot(used,streakSlot,"gui.slots.streak");
        registerSlot(used,totalSlot,"gui.slots.total");
        registerSlot(used,claimSlot,"gui.slots.claim-button");
        if (backSlot >= 0) {
            registerSlot(used,backSlot,"gui.slots.back-button");
        }
        for (int i = 0; i < cycleSlots.size(); i++) {
            registerSlot(used,cycleSlots.get(i).intValue(),"gui.slots.cycle[" + i + "]");
        }
        for (int i = 0; i < milestoneSlots.size(); i++) {
            registerSlot(used,milestoneSlots.get(i).intValue(),"gui.slots.milestones[" + i + "]");
        }

        return new GuiSettings(size,title,fillerEnabled,fillerMaterialName,fillerData,fillerName,
                statusSlot,baseSlot,streakSlot,totalSlot,claimSlot,backSlot,cycleSlots,milestoneSlots);
    }

    private static int readSlot(ConfigurationSection slots,String key,int size) {
        String path = "gui.slots." + key;
        if (!slots.contains(key)) {
            throw new ConfigException("缺少槽位配置：" + path);
        }
        int slot = toInt(slots.get(key),path);
        validateSlot(slot,size,path);
        return slot;
    }

    private static int readOptionalSlot(ConfigurationSection slots,String key,int size,int defaultValue) {
        if (!slots.contains(key)) {
            return defaultValue;
        }
        String path = "gui.slots." + key;
        int slot = toInt(slots.get(key),path);
        if (slot < 0) {
            return -1;
        }
        validateSlot(slot,size,path);
        return slot;
    }

    private static List<Integer> readSlotList(ConfigurationSection slots,String key,int size) {
        String path = "gui.slots." + key;
        Object raw = slots.get(key);
        if (raw == null) {
            return new ArrayList<Integer>();
        }
        if (!(raw instanceof List)) {
            throw new ConfigException(path + " 必须是槽位列表");
        }
        List<?> source = (List<?>) raw;
        List<Integer> result = new ArrayList<Integer>(source.size());
        for (int i = 0; i < source.size(); i++) {
            String itemPath = path + "[" + i + "]";
            int slot = toInt(source.get(i),itemPath);
            validateSlot(slot,size,itemPath);
            result.add(Integer.valueOf(slot));
        }
        return result;
    }

    private static String readMaterialName(String raw,String path) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new ConfigException(path + " 不能为空");
        }
        return raw.trim().toUpperCase(java.util.Locale.ROOT);
    }

    private static int readData(Object raw,int defaultValue,String path) {
        if (raw == null) {
            return defaultValue;
        }
        int data = toInt(raw,path);
        if (data < 0 || data > 255) {
            throw new ConfigException(path + " 必须在 0 到 255 之间，当前为 " + data);
        }
        return data;
    }

    private static int toInt(Object raw,String path) {
        if (raw instanceof Number) {
            return ((Number) raw).intValue();
        }
        if (raw instanceof String) {
            try {
                return Integer.parseInt(((String) raw).trim());
            } catch (NumberFormatException e) {
                throw new ConfigException(path + " 不是有效整数：" + raw,e);
            }
        }
        throw new ConfigException(path + " 必须是整数");
    }

    private static void validateSlot(int slot,int size,String path) {
        if (slot < 0 || slot >= size) {
            throw new ConfigException(path + " 必须在 0 到 " + (size - 1) + " 之间，当前为 " + slot);
        }
    }

    private static void registerSlot(Set<Integer> used,int slot,String path) {
        if (!used.add(Integer.valueOf(slot))) {
            throw new ConfigException("槽位冲突：" + path + " 使用了重复槽位 " + slot);
        }
    }

    public int getSize() {
        return size;
    }

    public String getTitle() {
        return title;
    }

    public boolean isFillerEnabled() {
        return fillerEnabled;
    }

    public String getFillerMaterialName() {
        return fillerMaterialName;
    }

    public int getFillerData() {
        return fillerData;
    }

    public String getFillerName() {
        return fillerName;
    }

    public int getStatusSlot() {
        return statusSlot;
    }

    public int getBaseSlot() {
        return baseSlot;
    }

    public int getStreakSlot() {
        return streakSlot;
    }

    public int getTotalSlot() {
        return totalSlot;
    }

    public int getClaimSlot() {
        return claimSlot;
    }

    public int getBackSlot() {
        return backSlot;
    }

    public List<Integer> getCycleSlots() {
        return cycleSlots;
    }

    public List<Integer> getMilestoneSlots() {
        return milestoneSlots;
    }
}