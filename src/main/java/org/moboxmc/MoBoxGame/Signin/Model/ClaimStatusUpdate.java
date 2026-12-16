package org.moboxmc.MoBoxGame.Signin.Model;

/**
 * 发放后更新领取记录状态所需的唯一键与状态。
 */
public final class ClaimStatusUpdate {
    private final String claimType;
    private final String claimKey;
    private final String scopeKey;
    private final String status;

    public ClaimStatusUpdate(ClaimGrant grant,String status) {
        this.claimType = grant.getClaimType();
        this.claimKey = grant.getClaimKey();
        this.scopeKey = grant.getScopeKey();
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

    public String getStatus() {
        return status;
    }
}
