package org.moboxmc.MoBoxGame.Signin.Service;

import org.junit.Test;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Database.SigninClaimRow;
import org.moboxmc.MoBoxGame.Signin.Database.SigninData;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRecord;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRepository;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimGrant;
import org.moboxmc.MoBoxGame.Signin.Model.SigninView;
import org.moboxmc.MoBoxGame.Signin.TestFixtures;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.UUID;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

public class SigninProgressTest {
    private static final UUID PLAYER = UUID.fromString("aaaaaaaa-bbbb-cccc-dddd-eeeeeeeeeeee");
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    @Test
    public void unsignedContinuingPlayerIsOnNextCycleDay() throws Exception {
        SigninSettings settings = TestFixtures.defaultSettings();
        Instant now = noon(2026,12,16);
        SigninRecord record = new SigninRecord(PLAYER,"Alice",LocalDate.of(2026,12,15),6,6,100L);
        SigninView view = SigninProgress.evaluate(new SigninData(record,Arrays.<SigninClaimRow>asList()),
                now,settings);
        assertFalse(view.getStatus().isSignedToday());
        assertTrue(view.isCanClaimToday());
        assertEquals(7,view.getNextStreakDays());
        assertEquals(1,view.getCurrentCycle());
        assertEquals(6,view.getCompletedCycleDays());
    }

    @Test
    public void signedTodayDisablesClaimAndShowsCompletedDay() throws Exception {
        SigninSettings settings = TestFixtures.defaultSettings();
        Instant now = noon(2026,12,16);
        SigninRecord record = new SigninRecord(PLAYER,"Alice",LocalDate.of(2026,12,16),7,7,100L);
        SigninView view = SigninProgress.evaluate(new SigninData(record,Arrays.<SigninClaimRow>asList()),
                now,settings);
        assertTrue(view.getStatus().hasSignedToday());
        assertFalse(view.isCanClaimToday());
        assertEquals(7,view.getCompletedCycleDays());
        assertEquals(1,view.getCurrentCycle());
    }

    @Test
    public void nextCycleAndClaimSetsAreReadFromRows() throws Exception {
        SigninSettings settings = TestFixtures.defaultSettings();
        Instant now = noon(2026,12,17);
        SigninRecord record = new SigninRecord(PLAYER,"Alice",LocalDate.of(2026,12,16),7,7,100L);
        SigninClaimRow cycle = new SigninClaimRow(ClaimGrant.TYPE_CYCLE,"day-1","cycle-2026-12-17",
                "2026-12-17",SigninRepository.STATUS_PENDING);
        SigninClaimRow milestone = new SigninClaimRow(ClaimGrant.TYPE_MILESTONE,"milestone-7","lifetime",
                "2026-12-10",SigninRepository.STATUS_GRANTED);
        SigninClaimRow failed = new SigninClaimRow(ClaimGrant.TYPE_BASE,"base","2026-12-16",
                "2026-12-16",SigninRepository.STATUS_DELIVERY_FAILED);
        SigninView view = SigninProgress.evaluate(new SigninData(record,Arrays.asList(cycle,milestone,failed)),
                now,settings);
        assertEquals(2,view.getCurrentCycle());
        assertEquals(0,view.getCompletedCycleDays());
        assertEquals(8,view.getNextStreakDays());
        assertTrue(view.getClaimedCycleDays().contains(Integer.valueOf(1)));
        assertTrue(view.getClaimedMilestoneDays().contains(Integer.valueOf(7)));
        assertEquals(1L,view.getPendingClaims());
        assertEquals(1L,view.getFailedClaims());
    }

    @Test
    public void staleStreakShowsCycleOne() throws Exception {
        SigninSettings settings = TestFixtures.defaultSettings();
        Instant now = noon(2026,12,16);
        SigninRecord record = new SigninRecord(PLAYER,"Alice",LocalDate.of(2026,12,14),10,10,100L);
        SigninClaimRow oldCycle = new SigninClaimRow(ClaimGrant.TYPE_CYCLE,"day-1","cycle-2026-12-01",
                "2026-12-14",SigninRepository.STATUS_GRANTED);
        SigninView view = SigninProgress.evaluate(new SigninData(record,Arrays.asList(oldCycle)),
                now,settings);
        assertEquals(1,view.getNextStreakDays());
        assertEquals(1,view.getCurrentCycle());
        assertEquals(0,view.getCompletedCycleDays());
        assertFalse(view.getClaimedCycleDays().contains(Integer.valueOf(1)));
    }

    private static Instant noon(int year,int month,int day) {
        return LocalDateTime.of(year,month,day,12,0).atZone(SHANGHAI).toInstant();
    }
}