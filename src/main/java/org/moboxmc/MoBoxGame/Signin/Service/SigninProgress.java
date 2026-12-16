package org.moboxmc.MoBoxGame.Signin.Service;

import org.moboxmc.MoBoxGame.Signin.API.SigninStatus;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Database.SigninClaimRow;
import org.moboxmc.MoBoxGame.Signin.Database.SigninData;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRecord;
import org.moboxmc.MoBoxGame.Signin.Database.SigninRepository;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimGrant;
import org.moboxmc.MoBoxGame.Signin.Model.SigninTime;
import org.moboxmc.MoBoxGame.Signin.Model.SigninView;

import java.time.Instant;
import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * 将数据库记录转换为当前周期的签到展示状态。
 */
public final class SigninProgress {
    private SigninProgress() {
    }

    public static SigninView evaluate(SigninData data,Instant now,SigninSettings settings) {
        if (data == null || now == null || settings == null) {
            throw new IllegalArgumentException("签到进度参数不能为空");
        }
        SigninRecord record = data.getRecord();
        LocalDate today = SigninTime.effectiveDate(now,settings.getTimeZone(),settings.getResetTime());
        boolean signedToday = record.getLastSigninDate() != null && today.equals(record.getLastSigninDate());
        int cycleLength = settings.getRewards().getCycleLength();
        int nextStreakDays;
        int currentCycle;
        int completedCycleDays;
        boolean canClaim;
        if (signedToday) {
            nextStreakDays = Math.max(1,record.getStreakDays());
            currentCycle = ((nextStreakDays - 1) / cycleLength) + 1;
            completedCycleDays = ((nextStreakDays - 1) % cycleLength) + 1;
            canClaim = false;
        } else {
            boolean continuing = record.getLastSigninDate() != null
                    && record.getLastSigninDate().plusDays(1L).equals(today);
            nextStreakDays = continuing ? record.getStreakDays() + 1 : 1;
            currentCycle = ((nextStreakDays - 1) / cycleLength) + 1;
            completedCycleDays = (nextStreakDays - 1) % cycleLength;
            canClaim = true;
        }

        int displayCycleDay = signedToday ? completedCycleDays : completedCycleDays + 1;
        LocalDate displayCycleStart = today.minusDays(Math.max(1,displayCycleDay) - 1L);
        String displayCycleScope = "cycle-" + displayCycleStart;
        Set<Integer> claimedCycleDays = new HashSet<Integer>();
        Set<Integer> claimedMilestoneDays = new HashSet<Integer>();
        long pendingClaims = 0L;
        long failedClaims = 0L;
        List<SigninClaimRow> claims = data.getClaims();
        for (int i = 0; i < claims.size(); i++) {
            SigninClaimRow row = claims.get(i);
            if (SigninRepository.STATUS_PENDING.equals(row.getStatus())) {
                pendingClaims++;
            } else if (SigninRepository.STATUS_DELIVERY_FAILED.equals(row.getStatus())) {
                failedClaims++;
            }
            if (ClaimGrant.TYPE_CYCLE.equals(row.getClaimType())
                    && displayCycleScope.equals(row.getScopeKey())) {
                Integer day = parseSuffix(row.getClaimKey(),"day-");
                if (day != null) {
                    claimedCycleDays.add(day);
                }
            } else if (ClaimGrant.TYPE_MILESTONE.equals(row.getClaimType())) {
                Integer day = parseSuffix(row.getClaimKey(),"milestone-");
                if (day != null) {
                    claimedMilestoneDays.add(day);
                }
            }
        }

        SigninStatus status = new SigninStatus(record.getPlayerId(),record.getPlayerName(),
                record.getLastSigninDate(),record.getStreakDays(),record.getTotalDays(),signedToday,
                today,record.getUpdatedAt());
        String nextReset = SigninTime.formatDateTime(
                SigninTime.nextReset(now,settings.getTimeZone(),settings.getResetTime()),
                settings.getTimeZone());
        return new SigninView(status,canClaim,nextStreakDays,currentCycle,completedCycleDays,
                claimedCycleDays,claimedMilestoneDays,pendingClaims,failedClaims,nextReset);
    }

    private static Integer parseSuffix(String text,String prefix) {
        if (text == null || !text.startsWith(prefix)) {
            return null;
        }
        try {
            return Integer.valueOf(Integer.parseInt(text.substring(prefix.length())));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
