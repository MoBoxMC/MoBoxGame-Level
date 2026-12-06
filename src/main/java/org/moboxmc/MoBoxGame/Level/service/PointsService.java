package org.moboxmc.MoBoxGame.Level.service;

import org.moboxmc.MoBoxGame.Level.api.LeaderboardEntry;
import org.moboxmc.MoBoxGame.Level.api.PointAccount;
import org.moboxmc.MoBoxGame.Level.api.PointChangeResult;
import org.moboxmc.MoBoxGame.Level.api.PointChangeStatus;
import org.moboxmc.MoBoxGame.Level.api.PointsException;
import org.moboxmc.MoBoxGame.Level.database.Database;
import org.moboxmc.MoBoxGame.Level.database.TransactionRecord;
import org.moboxmc.MoBoxGame.Level.level.LevelCalculator;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * 玩家积分账户与幂等流水服务。
 */
public final class PointsService {
    private static final int MAX_KEY_LENGTH = 191;
    private static final int MAX_REASON_LENGTH = 255;
    private static final int MAX_SOURCE_LENGTH = 64;
    private static final int MAX_NAME_LENGTH = 32;

    private final Database database;
    private final LevelCalculator calculator;

    public PointsService(Database database,LevelCalculator calculator) {
        if (database == null) {
            throw new IllegalArgumentException("数据库不能为空");
        }
        if (calculator == null) {
            throw new IllegalArgumentException("等级计算器不能为空");
        }
        this.database = database;
        this.calculator = calculator;
    }

    public PointAccount getAccount(UUID playerId) throws PointsException {
        requirePlayerId(playerId);
        Connection connection = null;
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            connection = database.getConnection();
            statement = connection.prepareStatement("SELECT `player_name`,`points`,`updated_at` FROM `"
                    + database.table("players") + "` WHERE `player_uuid`=?");
            statement.setString(1,playerId.toString());
            resultSet = statement.executeQuery();
            if (!resultSet.next()) {
                return new PointAccount(playerId,"",0L,calculator.levelForPoints(0L),0L);
            }
            long points = resultSet.getLong("points");
            return new PointAccount(playerId,resultSet.getString("player_name"),points,
                    calculator.levelForPoints(points),resultSet.getLong("updated_at"));
        } catch (SQLException e) {
            throw new PointsException("读取玩家积分失败：" + playerId,e);
        } finally {
            close(resultSet);
            close(statement);
            Database.close(connection);
        }
    }

    public PointAccount ensureAccount(UUID playerId,String playerName) throws PointsException {
        requirePlayerId(playerId);
        String safeName = normalizeName(playerName,playerId);
        long now = System.currentTimeMillis();
        Connection connection = null;
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            connection = database.getConnection();
            statement = connection.prepareStatement("INSERT INTO `" + database.table("players")
                    + "` (`player_uuid`,`player_name`,`points`,`level`,`created_at`,`updated_at`)"
                    + " VALUES (?,?,0,1,?,?) ON DUPLICATE KEY UPDATE"
                    + " `player_name`=VALUES(`player_name`),`updated_at`=VALUES(`updated_at`)");
            statement.setString(1,playerId.toString());
            statement.setString(2,safeName);
            statement.setLong(3,now);
            statement.setLong(4,now);
            statement.executeUpdate();
            close(statement);
            statement = connection.prepareStatement("SELECT `player_name`,`points`,`updated_at` FROM `"
                    + database.table("players") + "` WHERE `player_uuid`=?");
            statement.setString(1,playerId.toString());
            resultSet = statement.executeQuery();
            if (!resultSet.next()) {
                throw new SQLException("玩家账户写入后仍无法读取");
            }
            long points = resultSet.getLong("points");
            return new PointAccount(playerId,resultSet.getString("player_name"),points,
                    calculator.levelForPoints(points),resultSet.getLong("updated_at"));
        } catch (SQLException e) {
            throw new PointsException("初始化玩家积分账户失败：" + playerId,e);
        } finally {
            close(resultSet);
            close(statement);
            Database.close(connection);
        }
    }

    public PointChangeResult changePoints(UUID playerId,String playerName,long amount,String transactionKey,
                                          String reason,String source) throws PointsException {
        return apply(playerId,playerName,amount,transactionKey,reason,source,false);
    }

    public PointChangeResult setPoints(UUID playerId,String playerName,long targetPoints,String transactionKey,
                                       String reason,String source) throws PointsException {
        if (targetPoints < 0L) {
            throw new IllegalArgumentException("目标积分不能为负数");
        }
        return apply(playerId,playerName,targetPoints,transactionKey,reason,source,true);
    }

    private PointChangeResult apply(UUID playerId,String playerName,long amountOrTarget,String transactionKey,
                                    String reason,String source,boolean absolute) throws PointsException {
        requirePlayerId(playerId);
        String key = normalizeKey(transactionKey);
        String safeName = normalizeName(playerName,playerId);
        String safeReason = normalizeText(reason,"未填写原因",MAX_REASON_LENGTH);
        String safeSource = normalizeText(source,"unknown",MAX_SOURCE_LENGTH);
        long now = System.currentTimeMillis();
        Connection connection = null;
        SQLException failure = null;
        try {
            connection = database.getConnection();
            connection.setAutoCommit(false);

            TransactionRecord existing = findTransaction(connection,key);
            if (existing != null) {
                verifyDuplicate(existing,playerId,amountOrTarget,absolute);
                Database.rollback(connection);
                return duplicateResult(existing);
            }

            ensurePlayerRow(connection,playerId,safeName,now);
            PlayerRow before = lockPlayerRow(connection,playerId);
            if (before == null) {
                throw new SQLException("无法锁定玩家账户：" + playerId);
            }

            long actualAmount;
            long newPoints;
            if (absolute) {
                newPoints = amountOrTarget;
                actualAmount = newPoints - before.points;
            } else {
                if (amountOrTarget < 0L
                        && (amountOrTarget == Long.MIN_VALUE || before.points < -amountOrTarget)) {
                    Database.rollback(connection);
                    return new PointChangeResult(PointChangeStatus.INSUFFICIENT_POINTS,
                            before.toAccount(playerId,calculator),
                            before.toAccount(playerId,calculator),
                            0L,key,0L);
                }
                newPoints = safeAdd(before.points,amountOrTarget);
                actualAmount = amountOrTarget;
            }

            int newLevel = calculator.levelForPoints(newPoints);
            updatePlayerRow(connection,playerId,safeName,newPoints,newLevel,now);
            long transactionId = insertTransaction(connection,key,playerId,safeName,actualAmount,
                    before.points,newPoints,safeReason,safeSource,now);
            connection.commit();

            PointAccount beforeAccount = before.toAccount(playerId,calculator);
            PointAccount afterAccount = new PointAccount(playerId,safeName,newPoints,newLevel,now);
            return new PointChangeResult(PointChangeStatus.APPLIED,beforeAccount,afterAccount,
                    actualAmount,key,transactionId);
        } catch (PointsException e) {
            Database.rollback(connection);
            throw e;
        } catch (RuntimeException e) {
            Database.rollback(connection);
            throw e;
        } catch (SQLException e) {
            failure = e;
            Database.rollback(connection);
        } finally {
            Database.close(connection);
        }

        if (failure != null && Database.isDuplicateKey(failure)) {
            TransactionRecord existing = loadTransaction(key);
            if (existing != null) {
                verifyDuplicate(existing,playerId,amountOrTarget,absolute);
                return duplicateResult(existing);
            }
        }
        throw new PointsException("写入积分流水失败：" + key,failure);
    }

    private void ensurePlayerRow(Connection connection,UUID playerId,String playerName,long now)
            throws SQLException {
        PreparedStatement statement = null;
        try {
            statement = connection.prepareStatement("INSERT INTO `" + database.table("players")
                    + "` (`player_uuid`,`player_name`,`points`,`level`,`created_at`,`updated_at`)"
                    + " VALUES (?,?,0,1,?,?) ON DUPLICATE KEY UPDATE"
                    + " `player_name`=VALUES(`player_name`),`updated_at`=VALUES(`updated_at`)");
            statement.setString(1,playerId.toString());
            statement.setString(2,playerName);
            statement.setLong(3,now);
            statement.setLong(4,now);
            statement.executeUpdate();
        } finally {
            close(statement);
        }
    }

    private PlayerRow lockPlayerRow(Connection connection,UUID playerId) throws SQLException {
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            statement = connection.prepareStatement("SELECT `player_name`,`points` FROM `"
                    + database.table("players") + "` WHERE `player_uuid`=? FOR UPDATE");
            statement.setString(1,playerId.toString());
            resultSet = statement.executeQuery();
            if (!resultSet.next()) {
                return null;
            }
            return new PlayerRow(resultSet.getString("player_name"),resultSet.getLong("points"));
        } finally {
            close(resultSet);
            close(statement);
        }
    }

    private void updatePlayerRow(Connection connection,UUID playerId,String playerName,long points,int level,
                                 long now) throws SQLException {
        PreparedStatement statement = null;
        try {
            statement = connection.prepareStatement("UPDATE `" + database.table("players")
                    + "` SET `player_name`=?,`points`=?,`level`=?,`updated_at`=? WHERE `player_uuid`=?");
            statement.setString(1,playerName);
            statement.setLong(2,points);
            statement.setInt(3,level);
            statement.setLong(4,now);
            statement.setString(5,playerId.toString());
            if (statement.executeUpdate() != 1) {
                throw new SQLException("更新玩家账户失败：" + playerId);
            }
        } finally {
            close(statement);
        }
    }

    private long insertTransaction(Connection connection,String key,UUID playerId,String playerName,long amount,
                                   long before,long after,String reason,String source,long now)
            throws SQLException {
        PreparedStatement statement = null;
        ResultSet keys = null;
        try {
            statement = connection.prepareStatement("INSERT INTO `" + database.table("transactions")
                    + "` (`transaction_key`,`player_uuid`,`player_name`,`amount`,`balance_before`,"
                    + "`balance_after`,`reason`,`source`,`created_at`) VALUES (?,?,?,?,?,?,?,?,?)",
                    Statement.RETURN_GENERATED_KEYS);
            statement.setString(1,key);
            statement.setString(2,playerId.toString());
            statement.setString(3,playerName);
            statement.setLong(4,amount);
            statement.setLong(5,before);
            statement.setLong(6,after);
            statement.setString(7,reason);
            statement.setString(8,source);
            statement.setLong(9,now);
            if (statement.executeUpdate() != 1) {
                throw new SQLException("积分流水未写入");
            }
            keys = statement.getGeneratedKeys();
            return keys.next() ? keys.getLong(1) : -1L;
        } finally {
            close(keys);
            close(statement);
        }
    }

    private TransactionRecord findTransaction(Connection connection,String key) throws SQLException {
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            statement = connection.prepareStatement("SELECT `id`,`transaction_key`,`player_uuid`,`player_name`,"
                    + "`amount`,`balance_before`,`balance_after`,`reason`,`source`,`created_at` FROM `"
                    + database.table("transactions") + "` WHERE `transaction_key`=?");
            statement.setString(1,key);
            resultSet = statement.executeQuery();
            return resultSet.next() ? readTransaction(resultSet) : null;
        } finally {
            close(resultSet);
            close(statement);
        }
    }

    private TransactionRecord loadTransaction(String key) throws PointsException {
        Connection connection = null;
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            connection = database.getConnection();
            statement = connection.prepareStatement("SELECT `id`,`transaction_key`,`player_uuid`,`player_name`,"
                    + "`amount`,`balance_before`,`balance_after`,`reason`,`source`,`created_at` FROM `"
                    + database.table("transactions") + "` WHERE `transaction_key`=?");
            statement.setString(1,key);
            resultSet = statement.executeQuery();
            return resultSet.next() ? readTransaction(resultSet) : null;
        } catch (SQLException e) {
            throw new PointsException("读取已存在积分流水失败：" + key,e);
        } finally {
            close(resultSet);
            close(statement);
            Database.close(connection);
        }
    }

    private TransactionRecord readTransaction(ResultSet resultSet) throws SQLException {
        return new TransactionRecord(resultSet.getLong("id"),
                resultSet.getString("transaction_key"),
                UUID.fromString(resultSet.getString("player_uuid")),
                resultSet.getString("player_name"),
                resultSet.getLong("amount"),
                resultSet.getLong("balance_before"),
                resultSet.getLong("balance_after"),
                resultSet.getString("reason"),
                resultSet.getString("source"),
                resultSet.getLong("created_at"));
    }

    private void verifyDuplicate(TransactionRecord existing,UUID playerId,long requested,boolean absolute)
            throws PointsException {
        if (!existing.getPlayerId().equals(playerId)) {
            throw new PointsException("幂等键已被其他玩家占用：" + existing.getTransactionKey());
        }
        if (absolute) {
            if (existing.getBalanceAfter() != requested) {
                throw new PointsException("幂等键已被不同目标积分占用：" + existing.getTransactionKey());
            }
        } else if (existing.getAmount() != requested) {
            throw new PointsException("幂等键已被不同积分变更占用：" + existing.getTransactionKey());
        }
    }

    private PointChangeResult duplicateResult(TransactionRecord existing) {
        int beforeLevel = calculator.levelForPoints(existing.getBalanceBefore());
        int afterLevel = calculator.levelForPoints(existing.getBalanceAfter());
        PointAccount before = new PointAccount(existing.getPlayerId(),existing.getPlayerName(),
                existing.getBalanceBefore(),beforeLevel,existing.getCreatedAt());
        PointAccount after = new PointAccount(existing.getPlayerId(),existing.getPlayerName(),
                existing.getBalanceAfter(),afterLevel,existing.getCreatedAt());
        return new PointChangeResult(PointChangeStatus.DUPLICATE,before,after,
                existing.getAmount(),existing.getTransactionKey(),existing.getId());
    }

    public List<LeaderboardEntry> getLeaderboard(int limit) throws PointsException {
        return getLeaderboard(limit,0);
    }

    public List<LeaderboardEntry> getLeaderboard(int limit,int offset) throws PointsException {
        if (limit <= 0 || limit > 500) {
            throw new IllegalArgumentException("排行榜数量必须位于 1-500");
        }
        if (offset < 0) {
            throw new IllegalArgumentException("排行榜偏移量不能为负数");
        }
        Connection connection = null;
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        List<LeaderboardEntry> result = new ArrayList<LeaderboardEntry>();
        try {
            connection = database.getConnection();
            statement = connection.prepareStatement("SELECT `player_uuid`,`player_name`,`points` FROM `"
                    + database.table("players") + "` ORDER BY `points` DESC,`created_at` ASC LIMIT "
                    + limit + " OFFSET " + offset);
            resultSet = statement.executeQuery();
            int rank = offset + 1;
            while (resultSet.next()) {
                long points = resultSet.getLong("points");
                result.add(new LeaderboardEntry(rank++,
                        UUID.fromString(resultSet.getString("player_uuid")),
                        resultSet.getString("player_name"),
                        points,
                        calculator.levelForPoints(points)));
            }
            return result;
        } catch (SQLException e) {
            throw new PointsException("读取积分排行榜失败",e);
        } finally {
            close(resultSet);
            close(statement);
            Database.close(connection);
        }
    }

    public int countAccounts() throws PointsException {
        Connection connection = null;
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            connection = database.getConnection();
            statement = connection.prepareStatement("SELECT COUNT(*) FROM `" + database.table("players") + "`");
            resultSet = statement.executeQuery();
            return resultSet.next() ? resultSet.getInt(1) : 0;
        } catch (SQLException e) {
            throw new PointsException("读取玩家总数失败",e);
        } finally {
            close(resultSet);
            close(statement);
            Database.close(connection);
        }
    }

    private long safeAdd(long left,long right) throws PointsException {
        if (right > 0L && left > Long.MAX_VALUE - right) {
            throw new PointsException("积分余额溢出");
        }
        if (right < 0L && left < Long.MIN_VALUE - right) {
            throw new PointsException("积分余额溢出");
        }
        return left + right;
    }

    private String normalizeKey(String key) {
        if (key == null || key.trim().isEmpty()) {
            throw new IllegalArgumentException("幂等键不能为空");
        }
        String result = key.trim();
        if (result.length() > MAX_KEY_LENGTH) {
            throw new IllegalArgumentException("幂等键长度不能超过 " + MAX_KEY_LENGTH);
        }
        return result;
    }

    private String normalizeName(String name,UUID playerId) {
        String result = name == null ? "" : name.trim();
        if (result.isEmpty()) {
            result = playerId.toString();
        }
        if (result.length() > MAX_NAME_LENGTH) {
            result = result.substring(0,MAX_NAME_LENGTH);
        }
        return result;
    }

    private String normalizeText(String value,String defaultValue,int maxLength) {
        String result = value == null ? "" : value.trim();
        if (result.isEmpty()) {
            result = defaultValue;
        }
        if (result.length() > maxLength) {
            result = result.substring(0,maxLength);
        }
        return result;
    }

    private void requirePlayerId(UUID playerId) {
        if (playerId == null) {
            throw new IllegalArgumentException("玩家 UUID 不能为空");
        }
    }

    private void close(ResultSet resultSet) {
        if (resultSet != null) {
            try {
                resultSet.close();
            } catch (SQLException ignored) {
                //关闭失败不影响主流程
            }
        }
    }

    private void close(Statement statement) {
        if (statement != null) {
            try {
                statement.close();
            } catch (SQLException ignored) {
                //关闭失败不影响主流程
            }
        }
    }

    private static final class PlayerRow {
        private final String playerName;
        private final long points;

        private PlayerRow(String playerName,long points) {
            this.playerName = playerName;
            this.points = points;
        }

        private PointAccount toAccount(UUID playerId,LevelCalculator calculator) {
            return new PointAccount(playerId,playerName,points,calculator.levelForPoints(points),
                    System.currentTimeMillis());
        }
    }
}