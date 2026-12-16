package org.moboxmc.MoBoxGame.Signin.Database;

import java.time.LocalDate;
import java.util.UUID;

/**
 * 玩家签到主表记录。
 */
public final class SigninRecord {
    private final UUID playerId;
    private final String playerName;
    private final LocalDate lastSigninDate;
    private final int streakDays;
    private final int totalDays;
    private final long updatedAt;

    public SigninRecord(UUID playerId,String playerName,LocalDate lastSigninDate,int streakDays,
                        int totalDays,long updatedAt) {
        this.playerId = playerId;
        this.playerName = playerName == null ? "" : playerName;
        this.lastSigninDate = lastSigninDate;
        this.streakDays = Math.max(0,streakDays);
        this.totalDays = Math.max(0,totalDays);
        this.updatedAt = updatedAt;
    }

    public static SigninRecord empty(UUID playerId,String playerName) {
        return new SigninRecord(playerId,playerName,null,0,0,0L);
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

    public long getUpdatedAt() {
        return updatedAt;
    }
}
