package org.moboxmc.MoBoxGame.Level.api;

/**
 * 一次积分变更的幂等结果。
 */
public final class PointChangeResult {
    private final PointChangeStatus status;
    private final PointAccount accountBefore;
    private final PointAccount accountAfter;
    private final long appliedAmount;
    private final String transactionKey;
    private final long transactionId;

    public PointChangeResult(PointChangeStatus status,PointAccount accountBefore,PointAccount accountAfter,
                             long appliedAmount,String transactionKey,long transactionId) {
        this.status = status;
        this.accountBefore = accountBefore;
        this.accountAfter = accountAfter;
        this.appliedAmount = appliedAmount;
        this.transactionKey = transactionKey;
        this.transactionId = transactionId;
    }

    public PointChangeStatus getStatus() {
        return status;
    }

    public PointAccount getAccountBefore() {
        return accountBefore;
    }

    public PointAccount getAccountAfter() {
        return accountAfter;
    }

    public long getAppliedAmount() {
        return appliedAmount;
    }

    public String getTransactionKey() {
        return transactionKey;
    }

    public long getTransactionId() {
        return transactionId;
    }

    public boolean isApplied() {
        return status == PointChangeStatus.APPLIED;
    }
}