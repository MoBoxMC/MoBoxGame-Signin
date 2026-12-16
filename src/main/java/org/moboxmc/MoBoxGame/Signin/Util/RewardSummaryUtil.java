package org.moboxmc.MoBoxGame.Signin.Util;

import org.moboxmc.MoBoxGame.Signin.Config.MessageBundle;
import org.moboxmc.MoBoxGame.Signin.Config.RewardDefinition;
import org.moboxmc.MoBoxGame.Signin.Config.RewardItemDefinition;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 把奖励定义汇总为菜单和消息使用的可读文本。
 */
public final class RewardSummaryUtil {
    private RewardSummaryUtil() {
    }

    public static String summarize(RewardDefinition reward,MessageBundle messages) {
        if (messages == null) {
            return "";
        }
        if (reward == null) {
            return messages.get("reward.summary.none",Collections.<String,Object>emptyMap());
        }
        List<String> parts = new ArrayList<String>();
        List<RewardItemDefinition> items = reward.getItems();
        for (int i = 0; i < items.size(); i++) {
            RewardItemDefinition item = items.get(i);
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            String itemName = item.getDisplayName();
            if (itemName == null || itemName.trim().isEmpty()) {
                itemName = item.getMaterial().name();
            } else {
                itemName = TextUtil.color(itemName);
            }
            placeholders.put("item",itemName);
            placeholders.put("amount",String.valueOf(item.getAmount()));
            parts.add(messages.get("reward.summary.item",placeholders));
        }
        if (!reward.getCommands().isEmpty()) {
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("count",String.valueOf(reward.getCommands().size()));
            parts.add(messages.get("reward.summary.commands",placeholders));
        }
        if (!reward.getEconomyCommands().isEmpty()) {
            Map<String,Object> placeholders = new LinkedHashMap<String,Object>();
            placeholders.put("count",String.valueOf(reward.getEconomyCommands().size()));
            parts.add(messages.get("reward.summary.economy-commands",placeholders));
        }
        if (parts.isEmpty()) {
            return messages.get("reward.summary.none",Collections.<String,Object>emptyMap());
        }
        String separator = messages.get("reward.summary.separator",Collections.<String,Object>emptyMap());
        StringBuilder builder = new StringBuilder();
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) {
                builder.append(separator);
            }
            builder.append(parts.get(i));
        }
        return builder.toString();
    }
}
