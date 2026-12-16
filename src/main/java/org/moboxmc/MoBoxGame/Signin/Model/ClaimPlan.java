package org.moboxmc.MoBoxGame.Signin.Model;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一次签到的纯计算结果。
 */
public final class ClaimPlan {
    private final LocalDate signinDate;
    private final int newStreakDays;
    private final int newTotalDays;
    private final List<ClaimGrant> grants;

    public ClaimPlan(LocalDate signinDate,int newStreakDays,int newTotalDays,List<ClaimGrant> grants) {
        this.signinDate = signinDate;
        this.newStreakDays = newStreakDays;
        this.newTotalDays = newTotalDays;
        this.grants = Collections.unmodifiableList(new ArrayList<ClaimGrant>(
                grants == null ? Collections.<ClaimGrant>emptyList() : grants));
    }

    public LocalDate getSigninDate() {
        return signinDate;
    }

    public int getNewStreakDays() {
        return newStreakDays;
    }

    public int getNewTotalDays() {
        return newTotalDays;
    }

    public List<ClaimGrant> getGrants() {
        return grants;
    }
}
