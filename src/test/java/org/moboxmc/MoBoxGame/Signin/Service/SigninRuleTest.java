package org.moboxmc.MoBoxGame.Signin.Service;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Signin.Config.RewardCatalog;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRecord;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimGrant;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimPlan;
import org.moboxmc.MoBoxGame.Signin.TestFixtures;

import java.time.LocalDate;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Set;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;

public class SigninRuleTest {
    private static final UUID PLAYER = UUID.fromString("11111111-2222-3333-4444-555555555555");

    @Test
    public void firstSigninGrantsBaseAndCycleDayOne() throws Exception {
        SigninSettings settings = TestFixtures.defaultSettings();
        ClaimPlan plan = SigninRule.plan(null,LocalDate.of(2026,12,16),
                settings.getRewards().getCycleLength(),settings.getRewards(),
                Collections.<Integer>emptySet());
        assertEquals(1,plan.getNewStreakDays());
        assertEquals(1,plan.getNewTotalDays());
        assertEquals(2,plan.getGrants().size());
        assertNotNull(find(plan,ClaimGrant.TYPE_BASE,"base","2026-12-16"));
        assertNotNull(find(plan,ClaimGrant.TYPE_CYCLE,"day-1","cycle-2026-12-16"));
        assertNull(find(plan,ClaimGrant.TYPE_MILESTONE,"milestone-7","lifetime"));
    }

    @Test
    public void seventhDayAddsMilestoneAndEighthWrapsCycle() throws Exception {
        SigninSettings settings = TestFixtures.defaultSettings();
        LocalDate day7 = LocalDate.of(2026,12,7);
        SigninRecord beforeDay7 = new SigninRecord(PLAYER,"Alice",day7.minusDays(1),6,6,100L);
        ClaimPlan plan7 = SigninRule.plan(beforeDay7,day7,7,settings.getRewards(),
                Collections.<Integer>emptySet());
        assertEquals(7,plan7.getNewStreakDays());
        assertNotNull(find(plan7,ClaimGrant.TYPE_CYCLE,"day-7","cycle-2026-12-01"));
        assertNotNull(find(plan7,ClaimGrant.TYPE_MILESTONE,"milestone-7","lifetime"));

        LocalDate day8 = day7.plusDays(1);
        SigninRecord beforeDay8 = new SigninRecord(PLAYER,"Alice",day7,7,7,200L);
        Set<Integer> claimed = new HashSet<Integer>();
        claimed.add(Integer.valueOf(7));
        ClaimPlan plan8 = SigninRule.plan(beforeDay8,day8,7,settings.getRewards(),claimed);
        assertEquals(8,plan8.getNewStreakDays());
        assertNotNull(find(plan8,ClaimGrant.TYPE_CYCLE,"day-1","cycle-2026-12-08"));
        assertNull(find(plan8,ClaimGrant.TYPE_MILESTONE,"milestone-7","lifetime"));
    }

    @Test
    public void missedDayResetsStreakButKeepsTotal() throws Exception {
        SigninSettings settings = TestFixtures.defaultSettings();
        SigninRecord old = new SigninRecord(PLAYER,"Alice",LocalDate.of(2026,12,14),20,20,100L);
        LocalDate today = LocalDate.of(2026,12,16);
        ClaimPlan plan = SigninRule.plan(old,today,settings.getRewards().getCycleLength(),
                settings.getRewards(),Collections.<Integer>emptySet());
        assertEquals(1,plan.getNewStreakDays());
        assertEquals(21,plan.getNewTotalDays());
        assertNotNull(find(plan,ClaimGrant.TYPE_CYCLE,"day-1","cycle-2026-12-16"));
        assertNull(find(plan,ClaimGrant.TYPE_MILESTONE,"milestone-7","lifetime"));
    }

    @Test
    public void disabledRewardsStillAdvanceSigninCounters() {
        RewardCatalog empty = new RewardCatalog(7,null,new LinkedHashMap<Integer,org.moboxmc.MoBoxGame.Signin.Config.RewardDefinition>(),
                new LinkedHashMap<Integer,org.moboxmc.MoBoxGame.Signin.Config.RewardDefinition>());
        ClaimPlan plan = SigninRule.plan(null,LocalDate.of(2026,12,16),7,empty,
                Collections.<Integer>emptySet());
        assertEquals(1,plan.getNewStreakDays());
        assertEquals(1,plan.getNewTotalDays());
        assertEquals(0,plan.getGrants().size());
    }

    private static ClaimGrant find(ClaimPlan plan,String type,String key,String scope) {
        for (int i = 0; i < plan.getGrants().size(); i++) {
            ClaimGrant grant = plan.getGrants().get(i);
            if (type.equals(grant.getClaimType()) && key.equals(grant.getClaimKey())
                    && scope.equals(grant.getScopeKey())) {
                return grant;
            }
        }
        return null;
    }
}
