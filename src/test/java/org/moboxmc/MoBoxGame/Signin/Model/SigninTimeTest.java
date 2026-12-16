package org.moboxmc.MoBoxGame.Signin.Model;

import org.junit.Test;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;

import static org.junit.Assert.assertEquals;

public class SigninTimeTest {
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    @Test
    public void resetPointMovesEffectiveDateForward() {
        LocalTime reset = LocalTime.of(4,0);
        Instant before = LocalDateTime.of(2026,12,16,3,59,59).atZone(SHANGHAI).toInstant();
        Instant atReset = LocalDateTime.of(2026,12,16,4,0,0).atZone(SHANGHAI).toInstant();
        assertEquals(LocalDate.of(2026,12,15),SigninTime.effectiveDate(before,SHANGHAI,reset));
        assertEquals(LocalDate.of(2026,12,16),SigninTime.effectiveDate(atReset,SHANGHAI,reset));
    }

    @Test
    public void timezoneChangesCalendarDate() {
        Instant instant = Instant.parse("2026-12-16T18:30:00Z");
        LocalTime reset = LocalTime.MIDNIGHT;
        assertEquals(LocalDate.of(2026,12,17),
                SigninTime.effectiveDate(instant,SHANGHAI,reset));
        assertEquals(LocalDate.of(2026,12,16),
                SigninTime.effectiveDate(instant,ZoneId.of("UTC"),reset));
    }

    @Test
    public void nextResetAndFormattingFollowConfiguredZone() {
        LocalTime reset = LocalTime.of(4,0);
        Instant before = LocalDateTime.of(2026,12,16,3,59,0).atZone(SHANGHAI).toInstant();
        Instant atReset = LocalDateTime.of(2026,12,16,4,0,0).atZone(SHANGHAI).toInstant();
        assertEquals(LocalDateTime.of(2026,12,16,4,0,0).atZone(SHANGHAI).toInstant(),
                SigninTime.nextReset(before,SHANGHAI,reset));
        assertEquals(LocalDateTime.of(2026,12,17,4,0,0).atZone(SHANGHAI).toInstant(),
                SigninTime.nextReset(atReset,SHANGHAI,reset));
        assertEquals("2026-12-16 04:00",SigninTime.formatDateTime(atReset,SHANGHAI));
    }
}