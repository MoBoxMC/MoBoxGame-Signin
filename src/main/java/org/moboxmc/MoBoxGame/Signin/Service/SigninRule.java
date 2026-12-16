package org.moboxmc.MoBoxGame.Signin.Service;

import org.moboxmc.MoBoxGame.Signin.Config.RewardCatalog;
import org.moboxmc.MoBoxGame.Signin.Config.RewardDefinition;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRecord;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimGrant;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimPlan;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * 根据当前日期和既有签到记录计算连续天数、周期与里程碑奖励。
 */
public final class SigninRule {
    private SigninRule() {
    }

    public static ClaimPlan plan(SigninRecord record,LocalDate today,int cycleLength,
                                 RewardCatalog catalog,Set<Integer> claimedMilestoneDays) {
        if (today == null) {
            throw new IllegalArgumentException("签到日期不能为空");
        }
        if (cycleLength <= 0) {
            throw new IllegalArgumentException("周期天数必须大于 0");
        }
        if (catalog == null) {
            throw new IllegalArgumentException("奖励目录不能为空");
        }
        int previousStreak = record == null ? 0 : record.getStreakDays();
        int previousTotal = record == null ? 0 : record.getTotalDays();
        boolean continuing = record != null && record.getLastSigninDate() != null
                && record.getLastSigninDate().plusDays(1L).equals(today);
        int newStreak = continuing ? previousStreak + 1 : 1;
        int newTotal = previousTotal + 1;

        List<ClaimGrant> grants = new ArrayList<ClaimGrant>();
        if (catalog.isBaseEnabled()) {
            grants.add(new ClaimGrant(ClaimGrant.TYPE_BASE,"base",today.toString(),
                    catalog.getBase(),1));
        }

        int cycleDay = ((newStreak - 1) % cycleLength) + 1;
        LocalDate cycleStartDate = today.minusDays(cycleDay - 1L);
        RewardDefinition cycleReward = catalog.getEnabledCycleReward(cycleDay);
        if (cycleReward != null) {
            grants.add(new ClaimGrant(ClaimGrant.TYPE_CYCLE,"day-" + cycleDay,
                    "cycle-" + cycleStartDate,cycleReward,cycleDay));
        }

        List<Integer> milestoneDays = catalog.getEnabledMilestoneDays();
        for (int i = 0; i < milestoneDays.size(); i++) {
            int milestoneDay = milestoneDays.get(i).intValue();
            if (milestoneDay > newStreak) {
                continue;
            }
            if (claimedMilestoneDays != null && claimedMilestoneDays.contains(Integer.valueOf(milestoneDay))) {
                continue;
            }
            RewardDefinition milestoneReward = catalog.getEnabledMilestoneReward(milestoneDay);
            if (milestoneReward != null) {
                grants.add(new ClaimGrant(ClaimGrant.TYPE_MILESTONE,"milestone-" + milestoneDay,
                        "lifetime",milestoneReward,milestoneDay));
            }
        }
        return new ClaimPlan(today,newStreak,newTotal,grants);
    }
}
