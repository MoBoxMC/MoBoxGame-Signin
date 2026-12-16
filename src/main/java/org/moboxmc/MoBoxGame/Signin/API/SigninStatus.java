package org.moboxmc.MoBoxGame.Signin.API;

import java.time.LocalDate;
import java.util.UUID;

/**
 * 玩家签到状态的不可变快照。
 */
public final class SigninStatus {
    private final UUID playerId;
    private final String playerName;
    private final LocalDate lastSigninDate;
    private final int streakDays;
    private final int totalDays;
    private final boolean signedToday;
    private final LocalDate effectiveDate;
    private final long updatedAt;

    public SigninStatus(UUID playerId,String playerName,LocalDate lastSigninDate,int streakDays,
                        int totalDays,boolean signedToday,LocalDate effectiveDate,long updatedAt) {
        this.playerId = playerId;
        this.playerName = playerName == null ? "" : playerName;
        this.lastSigninDate = lastSigninDate;
        this.streakDays = Math.max(0,streakDays);
        this.totalDays = Math.max(0,totalDays);
        this.signedToday = signedToday;
        this.effectiveDate = effectiveDate;
        this.updatedAt = updatedAt;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public String getPlayerName() {
        return playerName;
    }

    public LocalDate getLastSigninDate() {
        return lastSigninDate;
    }

    public int getStreakDays() {
        return streakDays;
    }

    public int getTotalDays() {
        return totalDays;
    }

    public boolean isSignedToday() {
        return signedToday;
    }

    public boolean hasSignedToday() {
        return signedToday;
    }

    public LocalDate getEffectiveDate() {
        return effectiveDate;
    }

    public long getUpdatedAt() {
        return updatedAt;
    }
}
