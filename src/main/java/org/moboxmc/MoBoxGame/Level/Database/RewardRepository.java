package org.moboxmc.MoBoxGame.Level.Database;

import org.moboxmc.MoBoxGame.Level.API.PointsException;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * 等级奖励唯一领取记录。
 */
public final class RewardRepository {
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_GRANTED = "GRANTED";
    public static final String STATUS_FAILED = "FAILED";

    private final Database database;

    public RewardRepository(Database database) {
        if (database == null) {
            throw new IllegalArgumentException("数据库不能为空");
        }
        this.database = database;
    }

    public Set<Integer> getClaimedLevels(UUID playerId) throws PointsException {
        Connection connection = null;
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        Set<Integer> result = new HashSet<Integer>();
        try {
            connection = database.getConnection();
            statement = connection.prepareStatement("SELECT `reward_level` FROM `"
                    + database.table("reward_claims") + "` WHERE `player_uuid`=?"
                    + " AND `status` IN (?,?)");
            statement.setString(1,playerId.toString());
            statement.setString(2,STATUS_PENDING);
            statement.setString(3,STATUS_GRANTED);
            resultSet = statement.executeQuery();
            while (resultSet.next()) {
                result.add(resultSet.getInt("reward_level"));
            }
            return result;
        } catch (SQLException e) {
            throw new PointsException("读取等级奖励领取记录失败：" + playerId,e);
        } finally {
            close(resultSet);
            close(statement);
            Database.close(connection);
        }
    }

    public boolean tryBeginClaim(UUID playerId,int rewardLevel,long now) throws PointsException {
        Connection connection = null;
        PreparedStatement update = null;
        PreparedStatement insert = null;
        try {
            connection = database.getConnection();
            update = connection.prepareStatement("UPDATE `" + database.table("reward_claims")
                    + "` SET `status`=?,`updated_at`=? WHERE `player_uuid`=? AND `reward_level`=?"
                    + " AND (`status`=? OR (`status`=? AND `updated_at`<?))");
            update.setString(1,STATUS_PENDING);
            update.setLong(2,now);
            update.setString(3,playerId.toString());
            update.setInt(4,rewardLevel);
            update.setString(5,STATUS_FAILED);
            update.setString(6,STATUS_PENDING);
            update.setLong(7,now - 600000L);
            if (update.executeUpdate() == 1) {
                return true;
            }
            insert = connection.prepareStatement("INSERT IGNORE INTO `"
                    + database.table("reward_claims")
                    + "` (`player_uuid`,`reward_level`,`status`,`created_at`,`updated_at`)"
                    + " VALUES (?,?,?,?,?)");
            insert.setString(1,playerId.toString());
            insert.setInt(2,rewardLevel);
            insert.setString(3,STATUS_PENDING);
            insert.setLong(4,now);
            insert.setLong(5,now);
            return insert.executeUpdate() == 1;
        } catch (SQLException e) {
            throw new PointsException("创建等级奖励领取记录失败：" + playerId + " Lv." + rewardLevel,e);
        } finally {
            close(insert);
            close(update);
            Database.close(connection);
        }
    }

    public void finishClaim(UUID playerId,int rewardLevel,String status,long now) throws PointsException {
        Connection connection = null;
        PreparedStatement statement = null;
        try {
            connection = database.getConnection();
            statement = connection.prepareStatement("UPDATE `" + database.table("reward_claims")
                    + "` SET `status`=?,`updated_at`=? WHERE `player_uuid`=? AND `reward_level`=?");
            statement.setString(1,status);
            statement.setLong(2,now);
            statement.setString(3,playerId.toString());
            statement.setInt(4,rewardLevel);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PointsException("更新等级奖励领取状态失败：" + playerId + " Lv." + rewardLevel,e);
        } finally {
            close(statement);
            Database.close(connection);
        }
    }

    public void resetClaim(UUID playerId,int rewardLevel) throws PointsException {
        Connection connection = null;
        PreparedStatement statement = null;
        try {
            connection = database.getConnection();
            statement = connection.prepareStatement("DELETE FROM `" + database.table("reward_claims")
                    + "` WHERE `player_uuid`=? AND `reward_level`=?");
            statement.setString(1,playerId.toString());
            statement.setInt(2,rewardLevel);
            statement.executeUpdate();
        } catch (SQLException e) {
            throw new PointsException("重置等级奖励领取记录失败：" + playerId + " Lv." + rewardLevel,e);
        } finally {
            close(statement);
            Database.close(connection);
        }
    }

    public int recoverPendingClaims() throws PointsException {
        Connection connection = null;
        PreparedStatement statement = null;
        try {
            connection = database.getConnection();
            statement = connection.prepareStatement("UPDATE `" + database.table("reward_claims")
                    + "` SET `status`=?,`updated_at`=? WHERE `status`=? AND `updated_at`<?");
            long now = System.currentTimeMillis();
            statement.setString(1,STATUS_FAILED);
            statement.setLong(2,now);
            statement.setString(3,STATUS_PENDING);
            statement.setLong(4,now - 600000L);
            return statement.executeUpdate();
        } catch (SQLException e) {
            throw new PointsException("恢复未完成等级奖励记录失败",e);
        } finally {
            close(statement);
            Database.close(connection);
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

    private void close(PreparedStatement statement) {
        if (statement != null) {
            try {
                statement.close();
            } catch (SQLException ignored) {
                //关闭失败不影响主流程
            }
        }
    }
}