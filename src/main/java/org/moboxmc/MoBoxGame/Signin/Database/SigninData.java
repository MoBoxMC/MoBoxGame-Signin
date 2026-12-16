package org.moboxmc.MoBoxGame.Signin.Database;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * 一次玩家签到查询的记录快照。
 */
public final class SigninData {
    private final SigninRecord record;
    private final List<SigninClaimRow> claims;

    public SigninData(SigninRecord record,List<SigninClaimRow> claims) {
        this.record = record;
        this.claims = Collections.unmodifiableList(new ArrayList<SigninClaimRow>(
                claims == null ? Collections.<SigninClaimRow>emptyList() : claims));
    }

    public SigninRecord getRecord() {
        return record;
    }

    public List<SigninClaimRow> getClaims() {
        return claims;
    }
}
