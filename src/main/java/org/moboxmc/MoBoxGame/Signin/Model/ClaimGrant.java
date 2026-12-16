package org.moboxmc.MoBoxGame.Signin.Model;

import org.moboxmc.MoBoxGame.Signin.Config.RewardDefinition;

/**
 * 已提交到 SQLite 领取记录中的单笔奖励。
 */
public final class ClaimGrant {
    public static final String TYPE_BASE = "BASE";
    public static final String TYPE_CYCLE = "CYCLE";
    public static final String TYPE_MILESTONE = "MILESTONE";

    private final String claimType;
    private final String claimKey;
    private final String scopeKey;
    private final RewardDefinition reward;
    private final int day;

    public ClaimGrant(String claimType,String claimKey,String scopeKey,RewardDefinition reward,int day) {
        this.claimType = claimType;
        this.claimKey = claimKey;
        this.scopeKey = scopeKey;
        this.reward = reward;
        this.day = day;
    }

    public String getClaimType() {
        return claimType;
    }

    public String getClaimKey() {
        return claimKey;
    }

    public String getScopeKey() {
        return scopeKey;
    }

    public RewardDefinition getReward() {
        return reward;
    }

    public int getDay() {
        return day;
    }
}
