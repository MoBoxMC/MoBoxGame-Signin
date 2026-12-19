package org.moboxmc.MoBoxGame.Signin.Config;

import org.bukkit.Material;
import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.DateTimeException;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 配置与奖励目录加载器。
 *
 * 只读取文件，不回写文件，因此用户注释和未知配置键不会被删除。
 */
public final class ConfigLoader {
    public static final String CONFIG_RESOURCE = "moboxgame/signin/config.yml";
    public static final String MESSAGES_RESOURCE = "moboxgame/signin/messages.yml";
    private static final DateTimeFormatter RESET_TIME_FORMAT = DateTimeFormatter.ofPattern("HH:mm");
    private static final Pattern ENCHANTMENT_KEY = Pattern.compile("^[a-z0-9_.-]+:[a-z0-9_./-]+$");

    private ConfigLoader() {
    }

    public static YamlConfiguration loadYaml(Path path) {
        if (path == null) {
            throw new ConfigException("配置文件路径不能为空");
        }
        Reader reader = null;
        try {
            reader = Files.newBufferedReader(path,StandardCharsets.UTF_8);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return yaml;
        } catch (IOException e) {
            throw new ConfigException("读取配置文件失败：" + path,e);
        } catch (InvalidConfigurationException e) {
            throw new ConfigException("解析配置文件失败：" + path,e);
        } catch (RuntimeException e) {
            if (e instanceof ConfigException) {
                throw e;
            }
            throw new ConfigException("加载配置文件失败：" + path,e);
        } finally {
            if (reader != null) {
                try {
                    reader.close();
                } catch (IOException ignored) {
                    //关闭失败不覆盖原始异常
                }
            }
        }
    }

    public static SigninSettings loadSettings(Configuration config) {
        if (config == null) {
            throw new ConfigException("配置不能为空");
        }
        int version = config.getInt("config-version",-1);
        if (version != SigninSettings.CURRENT_CONFIG_VERSION) {
            throw new ConfigException("config-version 不受支持：当前为 " + version
                    + "，本版本只支持 " + SigninSettings.CURRENT_CONFIG_VERSION);
        }

        String messagesFile = readMessagesFile(config);
        String databasePath = validateRelativePath(config.getString("database.path","data/signin.db"),
                "database.path");
        int busyTimeoutMillis = requireIntInRange(config,"database.busy-timeout-millis",5000,1000,60000);
        int queueCapacity = requireIntInRange(config,"async.queue-capacity",512,16,65536);
        int shutdownTimeoutMillis = requireIntInRange(config,"async.shutdown-timeout-millis",5000,500,60000);

        String zoneText = config.getString("time.time-zone","Asia/Shanghai");
        if (zoneText == null || zoneText.trim().isEmpty()) {
            throw new ConfigException("time.time-zone 不能为空");
        }
        ZoneId zoneId;
        try {
            zoneId = ZoneId.of(zoneText.trim());
        } catch (DateTimeException e) {
            throw new ConfigException("time.time-zone 不是有效时区：" + zoneText,e);
        }

        String resetText = config.getString("time.reset-time","00:00");
        if (resetText == null || !resetText.trim().matches("\\d{2}:\\d{2}")) {
            throw new ConfigException("time.reset-time 必须使用 HH:mm 格式：" + resetText);
        }
        LocalTime resetTime;
        try {
            resetTime = LocalTime.parse(resetText.trim(),RESET_TIME_FORMAT);
        } catch (DateTimeParseException e) {
            throw new ConfigException("time.reset-time 不是有效时间：" + resetText,e);
        }

        int cycleLength = requireIntInRange(config,"rewards.cycle-length",7,1,54);
        RewardCatalog rewards = loadRewards(config,cycleLength);
        GuiSettings gui = GuiSettings.load(config,cycleLength,rewards.getEnabledMilestoneDays().size());

        return new SigninSettings(version,messagesFile,databasePath,busyTimeoutMillis,queueCapacity,
                shutdownTimeoutMillis,zoneId,resetTime,rewards,gui);
    }

    public static String readMessagesFile(Configuration config) {
        if (config == null) {
            throw new ConfigException("配置不能为空");
        }
        return validateRelativePath(config.getString("messages.file","messages.yml"),"messages.file");
    }

    public static Path resolveInside(Path root,String relative,String key) {
        if (root == null) {
            throw new ConfigException("数据目录不能为空");
        }
        String checked = validateRelativePath(relative,key);
        Path normalizedRoot = root.toAbsolutePath().normalize();
        Path resolved;
        try {
            resolved = normalizedRoot.resolve(Paths.get(checked)).normalize();
        } catch (RuntimeException e) {
            throw new ConfigException("配置项 " + key + " 不是有效路径：" + relative,e);
        }
        if (!resolved.startsWith(normalizedRoot)) {
            throw new ConfigException("配置项 " + key + " 必须位于插件数据目录内：" + relative);
        }
        return resolved;
    }

    private static String validateRelativePath(String raw,String key) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new ConfigException("配置项 " + key + " 不能为空");
        }
        String text = raw.trim();
        if (text.startsWith("/") || text.startsWith("\\") || text.matches("^[A-Za-z]:.*")) {
            throw new ConfigException("配置项 " + key + " 不能使用绝对路径：" + raw);
        }
        Path path;
        try {
            path = Paths.get(text);
        } catch (RuntimeException e) {
            throw new ConfigException("配置项 " + key + " 不是有效路径：" + raw,e);
        }
        if (path.isAbsolute() || path.getRoot() != null) {
            throw new ConfigException("配置项 " + key + " 必须使用相对路径：" + raw);
        }
        for (Path part : path) {
            if ("..".equals(part.toString())) {
                throw new ConfigException("配置项 " + key + " 不能越出插件数据目录：" + raw);
            }
        }
        return text.replace('\\','/');
    }

    private static RewardCatalog loadRewards(Configuration config,int cycleLength) {
        ConfigurationSection rewards = config.getConfigurationSection("rewards");
        if (rewards == null) {
            throw new ConfigException("缺少 rewards 配置节");
        }
        RewardDefinition base = null;
        ConfigurationSection baseSection = rewards.getConfigurationSection("base");
        if (rewards.contains("base") && baseSection == null) {
            throw new ConfigException("rewards.base 必须是配置节");
        }
        if (baseSection != null) {
            base = parseReward("base",baseSection,"daily-message","rewards.base");
        }

        Map<Integer,RewardDefinition> cycleRewards = new LinkedHashMap<Integer,RewardDefinition>();
        ConfigurationSection cycleSection = rewards.getConfigurationSection("cycle");
        if (rewards.contains("cycle") && cycleSection == null) {
            throw new ConfigException("rewards.cycle 必须是配置节");
        }
        if (cycleSection != null) {
            for (String key : cycleSection.getKeys(false)) {
                int day = parsePositiveKey(key,"rewards.cycle");
                if (day > cycleLength) {
                    throw new ConfigException("rewards.cycle." + key + " 超出 rewards.cycle-length=" + cycleLength);
                }
                Integer dayKey = Integer.valueOf(day);
                if (cycleRewards.containsKey(dayKey)) {
                    throw new ConfigException("rewards.cycle 存在重复天数：" + day);
                }
                ConfigurationSection rewardSection = cycleSection.getConfigurationSection(key);
                if (rewardSection == null) {
                    throw new ConfigException("rewards.cycle." + key + " 必须是配置节");
                }
                cycleRewards.put(dayKey,parseReward("cycle-" + day,rewardSection,"streak-message",
                        "rewards.cycle." + key));
            }
        }

        Map<Integer,RewardDefinition> milestoneRewards = new LinkedHashMap<Integer,RewardDefinition>();
        ConfigurationSection milestoneSection = rewards.getConfigurationSection("milestones");
        if (rewards.contains("milestones") && milestoneSection == null) {
            throw new ConfigException("rewards.milestones 必须是配置节");
        }
        if (milestoneSection != null) {
            for (String key : milestoneSection.getKeys(false)) {
                int day = parsePositiveKey(key,"rewards.milestones");
                if (day > 100000) {
                    throw new ConfigException("rewards.milestones." + key + " 天数过大");
                }
                Integer dayKey = Integer.valueOf(day);
                if (milestoneRewards.containsKey(dayKey)) {
                    throw new ConfigException("rewards.milestones 存在重复天数：" + day);
                }
                ConfigurationSection rewardSection = milestoneSection.getConfigurationSection(key);
                if (rewardSection == null) {
                    throw new ConfigException("rewards.milestones." + key + " 必须是配置节");
                }
                milestoneRewards.put(dayKey,parseReward("milestone-" + day,rewardSection,"streak-message",
                        "rewards.milestones." + key));
            }
        }
        return new RewardCatalog(cycleLength,base,cycleRewards,milestoneRewards);
    }

    private static RewardDefinition parseReward(String id,ConfigurationSection section,String messageKey,
                                                String context) {
        boolean enabled = section.getBoolean("enabled",true);
        String displayName = section.getString("display-name",id);
        if (displayName == null || displayName.trim().isEmpty()) {
            displayName = id;
        }
        String icon = section.getString("icon","CHEST");
        if (icon == null || icon.trim().isEmpty()) {
            icon = "CHEST";
        }
        int iconData = section.getInt("icon-data",0);
        if (iconData < 0 || iconData > 255) {
            throw new ConfigException(context + ".icon-data 必须在 0 到 255 之间");
        }
        List<RewardItemDefinition> items = parseItems(section,context);
        List<String> commands = readStringList(section,"commands",context + ".commands");
        List<String> economyCommands = readStringList(section,"economy-commands",context + ".economy-commands");
        String message = section.getString(messageKey,"");
        if (message == null) {
            message = "";
        }
        return new RewardDefinition(id,enabled,displayName,icon,iconData,items,commands,economyCommands,message);
    }

    private static List<RewardItemDefinition> parseItems(ConfigurationSection section,String context) {
        Object raw = section.get("items");
        List<RewardItemDefinition> result = new ArrayList<RewardItemDefinition>();
        if (raw == null) {
            return result;
        }
        if (!(raw instanceof List)) {
            throw new ConfigException(context + ".items 必须是列表");
        }
        List<?> source = (List<?>) raw;
        for (int i = 0; i < source.size(); i++) {
            Object itemRaw = source.get(i);
            String itemContext = context + ".items[" + i + "]";
            if (!(itemRaw instanceof Map)) {
                throw new ConfigException(itemContext + " 必须是配置映射");
            }
            Map<?,?> map = (Map<?,?>) itemRaw;
            String materialName = requireMapString(map,"material",itemContext);
            Material material = parseItemMaterial(materialName,itemContext + ".material");
            int amount = getMapInt(map,"amount",1,itemContext + ".amount");
            if (amount < 1 || amount > 6400) {
                throw new ConfigException(itemContext + ".amount 必须在 1 到 6400 之间，当前为 " + amount);
            }
            String displayName = optionalMapString(map,"name",itemContext + ".name");
            List<String> lore = readMapStringList(map,"lore",itemContext + ".lore");
            Map<String,Integer> enchantments = parseEnchantments(map.get("enchantments"),
                    itemContext + ".enchantments");
            boolean unbreakable = getMapBoolean(map,"unbreakable",false,itemContext + ".unbreakable");
            boolean glow = getMapBoolean(map,"glow",false,itemContext + ".glow");
            result.add(new RewardItemDefinition(material,amount,displayName,lore,enchantments,unbreakable,glow));
        }
        return result;
    }

    private static Map<String,Integer> parseEnchantments(Object raw,String context) {
        Map<String,Integer> result = new LinkedHashMap<String,Integer>();
        if (raw == null) {
            return result;
        }
        if (!(raw instanceof Map)) {
            throw new ConfigException(context + " 必须是附魔映射");
        }
        Map<?,?> map = (Map<?,?>) raw;
        for (Map.Entry<?,?> entry : map.entrySet()) {
            if (entry.getKey() == null) {
                throw new ConfigException(context + " 存在空附魔名");
            }
            String key = String.valueOf(entry.getKey()).trim().toLowerCase(Locale.ROOT);
            if (!key.contains(":")) {
                key = "minecraft:" + key;
            }
            if (!ENCHANTMENT_KEY.matcher(key).matches()) {
                throw new ConfigException(context + " 附魔名无效：" + entry.getKey());
            }
            int level = toInt(entry.getValue(),context + "." + key);
            if (level < 1 || level > 255) {
                throw new ConfigException(context + "." + key + " 等级必须在 1 到 255 之间");
            }
            result.put(key,Integer.valueOf(level));
        }
        return result;
    }

    private static List<String> readStringList(ConfigurationSection section,String key,String context) {
        Object raw = section.get(key);
        List<String> result = new ArrayList<String>();
        if (raw == null) {
            return result;
        }
        if (!(raw instanceof List)) {
            throw new ConfigException(context + " 必须是字符串列表");
        }
        List<?> source = (List<?>) raw;
        for (int i = 0; i < source.size(); i++) {
            Object value = source.get(i);
            if (value == null) {
                continue;
            }
            String text = String.valueOf(value).trim();
            if (!text.isEmpty()) {
                result.add(text);
            }
        }
        return result;
    }

    private static List<String> readMapStringList(Map<?,?> map,String key,String context) {
        Object raw = mapValue(map,key);
        List<String> result = new ArrayList<String>();
        if (raw == null) {
            return result;
        }
        if (!(raw instanceof List)) {
            throw new ConfigException(context + " 必须是字符串列表");
        }
        List<?> source = (List<?>) raw;
        for (int i = 0; i < source.size(); i++) {
            Object value = source.get(i);
            if (value != null) {
                result.add(String.valueOf(value));
            }
        }
        return result;
    }

    private static String requireMapString(Map<?,?> map,String key,String context) {
        Object raw = mapValue(map,key);
        if (!(raw instanceof String) || ((String) raw).trim().isEmpty()) {
            throw new ConfigException(context + "." + key + " 必须是非空字符串");
        }
        return ((String) raw).trim();
    }

    private static String optionalMapString(Map<?,?> map,String key,String context) {
        Object raw = mapValue(map,key);
        if (raw == null) {
            return null;
        }
        if (!(raw instanceof String)) {
            throw new ConfigException(context + " 必须是字符串");
        }
        return (String) raw;
    }

    private static int getMapInt(Map<?,?> map,String key,int defaultValue,String context) {
        Object raw = mapValue(map,key);
        if (raw == null) {
            return defaultValue;
        }
        return toInt(raw,context);
    }

    private static boolean getMapBoolean(Map<?,?> map,String key,boolean defaultValue,String context) {
        Object raw = mapValue(map,key);
        if (raw == null) {
            return defaultValue;
        }
        if (raw instanceof Boolean) {
            return ((Boolean) raw).booleanValue();
        }
        if (raw instanceof String) {
            String text = ((String) raw).trim();
            if ("true".equalsIgnoreCase(text)) {
                return true;
            }
            if ("false".equalsIgnoreCase(text)) {
                return false;
            }
        }
        throw new ConfigException(context + " 必须是 true 或 false");
    }

    private static Object mapValue(Map<?,?> map,String key) {
        for (Map.Entry<?,?> entry : map.entrySet()) {
            if (entry.getKey() != null && key.equals(String.valueOf(entry.getKey()))) {
                return entry.getValue();
            }
        }
        return null;
    }

    private static int parsePositiveKey(String key,String context) {
        int value;
        try {
            value = Integer.parseInt(key.trim());
        } catch (NumberFormatException e) {
            throw new ConfigException(context + " 的键必须为正整数：" + key,e);
        }
        if (value <= 0) {
            throw new ConfigException(context + " 的键必须为正整数：" + key);
        }
        return value;
    }

    private static int requireIntInRange(Configuration config,String path,int defaultValue,int min,int max) {
        int value = config.getInt(path,defaultValue);
        if (value < min || value > max) {
            throw new ConfigException(path + " 必须在 " + min + " 到 " + max + " 之间，当前为 " + value);
        }
        return value;
    }

    private static int toInt(Object raw,String context) {
        if (raw instanceof Number) {
            return ((Number) raw).intValue();
        }
        if (raw instanceof String) {
            try {
                return Integer.parseInt(((String) raw).trim());
            } catch (NumberFormatException e) {
                throw new ConfigException(context + " 不是有效整数：" + raw,e);
            }
        }
        throw new ConfigException(context + " 必须是整数");
    }

    private static Material parseItemMaterial(String raw,String context) {
        if (raw == null || raw.trim().isEmpty()) {
            throw new ConfigException(context + " 不能为空");
        }
        Material material = Material.matchMaterial(raw.trim());
        if (material == null || isAirMaterial(material)) {
            throw new ConfigException(context + " 不是有效物品材质：" + raw);
        }
        return material;
    }

    private static boolean isAirMaterial(Material material) {
        String name = material.name();
        return "AIR".equals(name) || "CAVE_AIR".equals(name) || "VOID_AIR".equals(name);
    }
}
