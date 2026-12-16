package org.moboxmc.MoBoxGame.Signin.Database;

/**
 * 领取记录表中的一行。
 */
public final class SigninClaimRow {
    private final String claimType;
    private final String claimKey;
    private final String scopeKey;
    private final String signinDate;
    private final String status;

    public SigninClaimRow(String claimType,String claimKey,String scopeKey,String signinDate,String status) {
        this.claimType = claimType;
        this.claimKey = claimKey;
        this.scopeKey = scopeKey;
        this.signinDate = signinDate;
        this.status = status;
    }

    public String getClaimType() {
        return claimType;
    }

    public String getClaimKey() {
        return claimKey;
    }

    public String getScopeKey() {
        return scopeKey;
    }

    public String getSigninDate() {
        return signinDate;
    }

    public String getStatus() {
        return status;
    }
}
