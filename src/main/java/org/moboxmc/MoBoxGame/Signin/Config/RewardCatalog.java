package org.moboxmc.MoBoxGame.Signin.Config;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 每日基础、周期和里程碑奖励目录。
 */
public final class RewardCatalog {
    private final int cycleLength;
    private final RewardDefinition base;
    private final Map<Integer,RewardDefinition> cycleRewards;
    private final Map<Integer,RewardDefinition> milestoneRewards;
    private final List<Integer> enabledMilestoneDays;

    public RewardCatalog(int cycleLength,RewardDefinition base,
                         Map<Integer,RewardDefinition> cycleRewards,
                         Map<Integer,RewardDefinition> milestoneRewards) {
        this.cycleLength = cycleLength;
        this.base = base;
        Map<Integer,RewardDefinition> copiedCycle = new LinkedHashMap<Integer,RewardDefinition>();
        if (cycleRewards != null) {
            copiedCycle.putAll(cycleRewards);
        }
        Map<Integer,RewardDefinition> copiedMilestones = new LinkedHashMap<Integer,RewardDefinition>();
        if (milestoneRewards != null) {
            copiedMilestones.putAll(milestoneRewards);
        }
        this.cycleRewards = Collections.unmodifiableMap(copiedCycle);
        this.milestoneRewards = Collections.unmodifiableMap(copiedMilestones);
        List<Integer> days = new ArrayList<Integer>();
        for (Map.Entry<Integer,RewardDefinition> entry : copiedMilestones.entrySet()) {
            if (entry.getValue() != null && entry.getValue().isEnabled()) {
                days.add(entry.getKey());
            }
        }
        Collections.sort(days);
        this.enabledMilestoneDays = Collections.unmodifiableList(days);
    }

    public int getCycleLength() {
        return cycleLength;
    }

    public RewardDefinition getBase() {
        return base;
    }

    public boolean isBaseEnabled() {
        return base != null && base.isEnabled();
    }

    public RewardDefinition getEnabledBaseReward() {
        return isBaseEnabled() ? base : null;
    }

    public RewardDefinition getCycleDefinition(int day) {
        return cycleRewards.get(Integer.valueOf(day));
    }

    public RewardDefinition getEnabledCycleReward(int day) {
        RewardDefinition definition = cycleRewards.get(Integer.valueOf(day));
        return definition != null && definition.isEnabled() ? definition : null;
    }

    public Map<Integer,RewardDefinition> getCycleRewards() {
        return cycleRewards;
    }

    public RewardDefinition getMilestoneDefinition(int day) {
        return milestoneRewards.get(Integer.valueOf(day));
    }

    public RewardDefinition getEnabledMilestoneReward(int day) {
        RewardDefinition definition = milestoneRewards.get(Integer.valueOf(day));
        return definition != null && definition.isEnabled() ? definition : null;
    }

    public Map<Integer,RewardDefinition> getMilestoneRewards() {
        return milestoneRewards;
    }

    public List<Integer> getEnabledMilestoneDays() {
        return enabledMilestoneDays;
    }
}
