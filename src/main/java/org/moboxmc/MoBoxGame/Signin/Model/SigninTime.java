package org.moboxmc.MoBoxGame.Signin.Model;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;

/**
 * 按时区与每日重置点计算签到日期。
 */
public final class SigninTime {
    private static final DateTimeFormatter DATE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    private SigninTime() {
    }

    public static LocalDate effectiveDate(Instant instant,ZoneId zoneId,LocalTime resetTime) {
        if (instant == null || zoneId == null || resetTime == null) {
            throw new IllegalArgumentException("签到时间参数不能为空");
        }
        ZonedDateTime local = instant.atZone(zoneId);
        LocalDate date = local.toLocalDate();
        if (local.toLocalTime().isBefore(resetTime)) {
            date = date.minusDays(1L);
        }
        return date;
    }

    public static Instant nextReset(Instant now,ZoneId zoneId,LocalTime resetTime) {
        if (now == null || zoneId == null || resetTime == null) {
            throw new IllegalArgumentException("重置时间参数不能为空");
        }
        ZonedDateTime local = now.atZone(zoneId);
        ZonedDateTime candidate = ZonedDateTime.of(local.toLocalDate(),resetTime,zoneId);
        if (!candidate.isAfter(local)) {
            candidate = ZonedDateTime.of(local.toLocalDate().plusDays(1L),resetTime,zoneId);
        }
        return candidate.toInstant();
    }

    public static String formatDateTime(Instant instant,ZoneId zoneId) {
        if (instant == null || zoneId == null) {
            return "";
        }
        return DATE_TIME_FORMAT.format(instant.atZone(zoneId));
    }
}
