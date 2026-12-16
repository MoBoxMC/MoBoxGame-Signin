package org.moboxmc.MoBoxGame.Signin.Database;

/**
 * 管理状态查询结果。
 */
public final class DatabaseStats {
    private final long totalPlayers;
    private final long signedToday;
    private final long pendingClaims;
    private final long failedClaims;

    public DatabaseStats(long totalPlayers,long signedToday,long pendingClaims,long failedClaims) {
        this.totalPlayers = totalPlayers;
        this.signedToday = signedToday;
        this.pendingClaims = pendingClaims;
        this.failedClaims = failedClaims;
    }

    public long getTotalPlayers() {
        return totalPlayers;
    }

    public long getSignedToday() {
        return signedToday;
    }

    public long getPendingClaims() {
        return pendingClaims;
    }

    public long getFailedClaims() {
        return failedClaims;
    }
}
