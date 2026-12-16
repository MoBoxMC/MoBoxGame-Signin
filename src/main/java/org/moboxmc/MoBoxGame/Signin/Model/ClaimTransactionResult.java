package org.moboxmc.MoBoxGame.Signin.Model;

import org.moboxmc.MoBoxGame.Signin.Database.SigninRecord;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * SQLite 签到事务的提交结果。
 */
public final class ClaimTransactionResult {
    private final boolean alreadySigned;
    private final SigninRecord record;
    private final LocalDate signinDate;
    private final List<ClaimGrant> grants;

    private ClaimTransactionResult(boolean alreadySigned,SigninRecord record,LocalDate signinDate,
                                   List<ClaimGrant> grants) {
        this.alreadySigned = alreadySigned;
        this.record = record;
        this.signinDate = signinDate;
        this.grants = Collections.unmodifiableList(new ArrayList<ClaimGrant>(
                grants == null ? Collections.<ClaimGrant>emptyList() : grants));
    }

    public static ClaimTransactionResult already(SigninRecord record,LocalDate signinDate) {
        return new ClaimTransactionResult(true,record,signinDate,Collections.<ClaimGrant>emptyList());
    }

    public static ClaimTransactionResult claimed(SigninRecord record,LocalDate signinDate,List<ClaimGrant> grants) {
        return new ClaimTransactionResult(false,record,signinDate,grants);
    }

    public boolean isAlreadySigned() {
        return alreadySigned;
    }

    public SigninRecord getRecord() {
        return record;
    }

    public LocalDate getSigninDate() {
        return signinDate;
    }

    public List<ClaimGrant> getGrants() {
        return grants;
    }
}
