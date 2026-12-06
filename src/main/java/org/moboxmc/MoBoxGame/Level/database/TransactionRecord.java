package org.moboxmc.MoBoxGame.Level.database;

import java.util.UUID;

/**
 * 数据库中的积分流水快照。
 */
public final class TransactionRecord {
    private final long id;
    private final String transactionKey;
    private final UUID playerId;
    private final String playerName;
    private final long amount;
    private final long balanceBefore;
    private final long balanceAfter;
    private final String reason;
    private final String source;
    private final long createdAt;

    public TransactionRecord(long id,String transactionKey,UUID playerId,String playerName,long amount,
                             long balanceBefore,long balanceAfter,String reason,String source,long createdAt) {
        this.id = id;
        this.transactionKey = transactionKey;
        this.playerId = playerId;
        this.playerName = playerName;
        this.amount = amount;
        this.balanceBefore = balanceBefore;
        this.balanceAfter = balanceAfter;
        this.reason = reason;
        this.source = source;
        this.createdAt = createdAt;
    }

    public long getId() {
        return id;
    }

    public String getTransactionKey() {
        return transactionKey;
    }

    public UUID getPlayerId() {
        return playerId;
    }

    public String getPlayerName() {
        return playerName;
    }

    public long getAmount() {
        return amount;
    }

    public long getBalanceBefore() {
        return balanceBefore;
    }

    public long getBalanceAfter() {
        return balanceAfter;
    }

    public String getReason() {
        return reason;
    }

    public String getSource() {
        return source;
    }

    public long getCreatedAt() {
        return createdAt;
    }
}