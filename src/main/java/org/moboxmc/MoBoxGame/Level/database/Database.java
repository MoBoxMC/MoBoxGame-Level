package org.moboxmc.MoBoxGame.Level.database;

import org.moboxmc.MoBoxGame.Level.config.DatabaseSettings;
import org.moboxmc.MoBoxGame.Lib.Platform.LibLogger;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * MySQL 连接与表结构入口。
 *
 * 第一版按操作创建连接，不引入额外连接池依赖。所有事务均由服务层显式提交或回滚。
 */
public final class Database {
    private static final String DRIVER_CLASS = "com.mysql.jdbc.Driver";

    private final DatabaseSettings settings;
    private final LibLogger logger;

    public Database(DatabaseSettings settings,LibLogger logger) {
        if (settings == null) {
            throw new IllegalArgumentException("数据库配置不能为空");
        }
        if (logger == null) {
            throw new IllegalArgumentException("日志器不能为空");
        }
        this.settings = settings;
        this.logger = logger;
    }

    public void initialize() throws SQLException {
        try {
            Class.forName(DRIVER_CLASS);
        } catch (ClassNotFoundException e) {
            throw new SQLException("找不到 MySQL JDBC 驱动：" + DRIVER_CLASS,e);
        }
        Connection connection = null;
        try {
            connection = getConnection();
            createTables(connection);
            logger.info("MySQL 表结构检查完成，数据库 " + settings.getDatabase()
                    + "，表前缀 " + settings.getTablePrefix());
        } finally {
            close(connection);
        }
    }

    private void createTables(Connection connection) throws SQLException {
        String players = table("players");
        String transactions = table("transactions");
        String rewards = table("reward_claims");
        Statement statement = null;
        try {
            statement = connection.createStatement();
            statement.execute("CREATE TABLE IF NOT EXISTS `" + players + "` ("
                    + "`player_uuid` CHAR(36) NOT NULL,"
                    + "`player_name` VARCHAR(32) NOT NULL,"
                    + "`points` BIGINT NOT NULL DEFAULT 0,"
                    + "`level` INT NOT NULL DEFAULT 1,"
                    + "`created_at` BIGINT NOT NULL,"
                    + "`updated_at` BIGINT NOT NULL,"
                    + "PRIMARY KEY (`player_uuid`),"
                    + "KEY `idx_level_points` (`points`)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8");
            statement.execute("CREATE TABLE IF NOT EXISTS `" + transactions + "` ("
                    + "`id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,"
                    + "`transaction_key` VARCHAR(191) COLLATE utf8_bin NOT NULL,"
                    + "`player_uuid` CHAR(36) NOT NULL,"
                    + "`player_name` VARCHAR(32) NOT NULL,"
                    + "`amount` BIGINT NOT NULL,"
                    + "`balance_before` BIGINT NOT NULL,"
                    + "`balance_after` BIGINT NOT NULL,"
                    + "`reason` VARCHAR(255) NOT NULL,"
                    + "`source` VARCHAR(64) NOT NULL,"
                    + "`created_at` BIGINT NOT NULL,"
                    + "PRIMARY KEY (`id`),"
                    + "UNIQUE KEY `uk_transaction_key` (`transaction_key`),"
                    + "KEY `idx_transaction_player` (`player_uuid`,`created_at`)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8");
            statement.execute("CREATE TABLE IF NOT EXISTS `" + rewards + "` ("
                    + "`id` BIGINT UNSIGNED NOT NULL AUTO_INCREMENT,"
                    + "`player_uuid` CHAR(36) NOT NULL,"
                    + "`reward_level` INT NOT NULL,"
                    + "`status` VARCHAR(16) NOT NULL,"
                    + "`created_at` BIGINT NOT NULL,"
                    + "`updated_at` BIGINT NOT NULL,"
                    + "PRIMARY KEY (`id`),"
                    + "UNIQUE KEY `uk_reward_player_level` (`player_uuid`,`reward_level`),"
                    + "KEY `idx_reward_status` (`status`)"
                    + ") ENGINE=InnoDB DEFAULT CHARSET=utf8");
        } finally {
            if (statement != null) {
                try {
                    statement.close();
                } catch (SQLException ignored) {
                    //关闭失败不影响主流程
                }
            }
        }
    }

    public Connection getConnection() throws SQLException {
        return DriverManager.getConnection(settings.buildJdbcUrl(),settings.getUsername(),settings.getPassword());
    }

    public String table(String suffix) {
        return settings.getTablePrefix() + suffix;
    }

    public static void close(Connection connection) {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                //关闭失败不回抛
            }
        }
    }

    public static void rollback(Connection connection) {
        if (connection != null) {
            try {
                connection.rollback();
            } catch (SQLException ignored) {
                //回滚失败由外层日志记录原始异常
            }
        }
    }

    public static boolean isDuplicateKey(SQLException exception) {
        if (exception == null) {
            return false;
        }
        if (exception.getErrorCode() == 1062) {
            return true;
        }
        String message = exception.getMessage();
        return "23000".equals(exception.getSQLState())
                && message != null
                && message.toLowerCase().contains("duplicate");
    }
}