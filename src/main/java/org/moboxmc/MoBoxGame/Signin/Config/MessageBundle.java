package org.moboxmc.MoBoxGame.Signin.Config;

import org.bukkit.configuration.Configuration;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.moboxmc.MoBoxGame.Signin.Integration.RuntimeBridge;
import org.moboxmc.MoBoxGame.Signin.Util.TextUtil;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * 本地消息模板与命名占位符解析。
 */
public final class MessageBundle {
    private final Configuration config;
    private final String localPrefix;

    private MessageBundle(Configuration config) {
        this.config = config;
        this.localPrefix = config.getString("prefix","&b[墨盒次元] &r");
    }

    public static MessageBundle load(Path path) {
        if (path == null) {
            throw new ConfigException("消息文件路径不能为空");
        }
        Reader reader = null;
        try {
            reader = Files.newBufferedReader(path,StandardCharsets.UTF_8);
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.load(reader);
            return new MessageBundle(yaml);
        } catch (IOException e) {
            throw new ConfigException("读取消息文件失败：" + path,e);
        } catch (InvalidConfigurationException e) {
            throw new ConfigException("解析消息文件失败：" + path,e);
        } catch (RuntimeException e) {
            if (e instanceof ConfigException) {
                throw e;
            }
            throw new ConfigException("加载消息文件失败：" + path,e);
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

    public String getPrefix(RuntimeBridge bridge) {
        if (bridge != null) {
            String global = bridge.getGlobalPrefix();
            if (global != null && !global.trim().isEmpty()) {
                return TextUtil.color(global);
            }
        }
        return TextUtil.color(localPrefix);
    }

    public boolean contains(String key) {
        return key != null && config.contains(key);
    }

    public String get(String key, Map<String,?> placeholders) {
        String template = config.getString(key,key);
        return formatRaw(template,placeholders);
    }

    public List<String> getList(String key, Map<String,?> placeholders) {
        Object raw = config.get(key);
        List<String> result = new ArrayList<String>();
        if (raw instanceof List) {
            List<?> source = (List<?>) raw;
            for (int i = 0; i < source.size(); i++) {
                Object value = source.get(i);
                if (value != null) {
                    result.add(formatRaw(String.valueOf(value),placeholders));
                }
            }
            return result;
        }
        if (raw instanceof String) {
            result.add(formatRaw((String) raw,placeholders));
            return result;
        }
        result.add(TextUtil.color(key));
        return result;
    }

    public String formatRaw(String template, Map<String,?> placeholders) {
        if (template == null) {
            return "";
        }
        String result = template;
        if (placeholders != null) {
            for (Map.Entry<String,?> entry : placeholders.entrySet()) {
                String value = entry.getValue() == null ? "" : String.valueOf(entry.getValue());
                result = result.replace("{" + entry.getKey() + "}",value);
            }
        }
        return TextUtil.color(result);
    }
}
