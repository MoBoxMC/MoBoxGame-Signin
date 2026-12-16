package org.moboxmc.MoBoxGame.Signin.Model;

import org.moboxmc.MoBoxGame.Signin.API.SigninStatus;

import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

/**
 * 菜单与状态命令使用的完整签到视图。
 */
public final class SigninView {
    private final SigninStatus status;
    private final boolean canClaimToday;
    private final int nextStreakDays;
    private final int currentCycle;
    private final int completedCycleDays;
    private final Set<Integer> claimedCycleDays;
    private final Set<Integer> claimedMilestoneDays;
    private final long pendingClaims;
    private final long failedClaims;
    private final String nextResetText;

    public SigninView(SigninStatus status,boolean canClaimToday,int nextStreakDays,int currentCycle,
                      int completedCycleDays,Set<Integer> claimedCycleDays,Set<Integer> claimedMilestoneDays,
                      long pendingClaims,long failedClaims,String nextResetText) {
        this.status = status;
        this.canClaimToday = canClaimToday;
        this.nextStreakDays = nextStreakDays;
        this.currentCycle = currentCycle;
        this.completedCycleDays = completedCycleDays;
        this.claimedCycleDays = Collections.unmodifiableSet(new HashSet<Integer>(claimedCycleDays));
        this.claimedMilestoneDays = Collections.unmodifiableSet(new HashSet<Integer>(claimedMilestoneDays));
        this.pendingClaims = pendingClaims;
        this.failedClaims = failedClaims;
        this.nextResetText = nextResetText == null ? "" : nextResetText;
    }

    public SigninStatus getStatus() {
        return status;
    }

    public boolean isCanClaimToday() {
        return canClaimToday;
    }

    public int getNextStreakDays() {
        return nextStreakDays;
    }

    public int getCurrentCycle() {
        return currentCycle;
    }

    public int getCompletedCycleDays() {
        return completedCycleDays;
    }

    public Set<Integer> getClaimedCycleDays() {
        return claimedCycleDays;
    }

    public Set<Integer> getClaimedMilestoneDays() {
        return claimedMilestoneDays;
    }

    public long getPendingClaims() {
        return pendingClaims;
    }

    public long getFailedClaims() {
        return failedClaims;
    }

    public String getNextResetText() {
        return nextResetText;
    }
}
