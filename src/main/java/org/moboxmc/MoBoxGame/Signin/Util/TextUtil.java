package org.moboxmc.MoBoxGame.Signin.Util;

import org.bukkit.ChatColor;

import java.util.ArrayList;
import java.util.List;

/**
 * 文本颜色和占位符工具。
 */
public final class TextUtil {
    private TextUtil() {
    }

    public static String color(String text) {
        if (text == null) {
            return "";
        }
        return ChatColor.translateAlternateColorCodes('&',text);
    }

    public static String replace(String template,String key,String value) {
        if (template == null) {
            return "";
        }
        return template.replace("{" + key + "}",value == null ? "" : value);
    }

    public static List<String> colorList(List<String> source) {
        List<String> result = new ArrayList<String>();
        if (source == null) {
            return result;
        }
        for (int i = 0; i < source.size(); i++) {
            result.add(color(source.get(i)));
        }
        return result;
    }
}
