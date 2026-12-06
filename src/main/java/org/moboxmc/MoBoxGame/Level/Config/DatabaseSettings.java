package org.moboxmc.MoBoxGame.Level.Config;

import org.moboxmc.MoBoxGame.Lib.Config.Config;

/**
 * MySQL 连接配置。
 */
public final class DatabaseSettings {
    private final String host;
    private final int port;
    private final String database;
    private final String username;
    private final String password;
    private final String tablePrefix;
    private final int connectTimeoutMillis;
    private final int socketTimeoutMillis;
    private final boolean useSsl;

    private DatabaseSettings(String host,int port,String database,String username,String password,
                             String tablePrefix,int connectTimeoutMillis,int socketTimeoutMillis,boolean useSsl) {
        this.host = host;
        this.port = port;
        this.database = database;
        this.username = username;
        this.password = password;
        this.tablePrefix = tablePrefix;
        this.connectTimeoutMillis = connectTimeoutMillis;
        this.socketTimeoutMillis = socketTimeoutMillis;
        this.useSsl = useSsl;
    }

    public static DatabaseSettings load(Config config) {
        String host = trim(config.getString("database.host","127.0.0.1"));
        int port = config.getInt("database.port",3306);
        String database = trim(config.getString("database.database","moboxgame"));
        String username = trim(config.getString("database.username","root"));
        String password = config.getString("database.password","");
        String tablePrefix = trim(config.getString("database.table-prefix","moboxgame_level_"));
        int connectTimeout = Math.max(1000,config.getInt("database.connect-timeout-millis",5000));
        int socketTimeout = Math.max(1000,config.getInt("database.socket-timeout-millis",10000));
        boolean useSsl = config.getBoolean("database.use-ssl",false);
        if (host.isEmpty()) {
            throw new IllegalArgumentException("数据库 host 不能为空");
        }
        if (host.indexOf('/') >= 0 || host.indexOf('?') >= 0 || host.indexOf('&') >= 0) {
            throw new IllegalArgumentException("数据库 host 含有非法字符：" + host);
        }
        if (port <= 0 || port > 65535) {
            throw new IllegalArgumentException("数据库端口必须位于 1-65535：" + port);
        }
        requireIdentifier(database,"database.database");
        requireIdentifier(tablePrefix,"database.table-prefix");
        return new DatabaseSettings(host,port,database,username,password,tablePrefix,
                connectTimeout,socketTimeout,useSsl);
    }

    private static String trim(String value) {
        return value == null ? "" : value.trim();
    }

    private static void requireIdentifier(String value,String field) {
        if (value == null || !value.matches("[A-Za-z0-9_]+")) {
            throw new IllegalArgumentException(field + " 只能包含字母、数字和下划线：" + value);
        }
    }

    public String buildJdbcUrl() {
        return "jdbc:mysql://" + host + ":" + port + "/" + database
                + "?useUnicode=true"
                + "&characterEncoding=utf8"
                + "&autoReconnect=true"
                + "&useSSL=" + useSsl
                + "&connectTimeout=" + connectTimeoutMillis
                + "&socketTimeout=" + socketTimeoutMillis;
    }

    public String getHost() {
        return host;
    }

    public int getPort() {
        return port;
    }

    public String getDatabase() {
        return database;
    }

    public String getUsername() {
        return username;
    }

    public String getPassword() {
        return password;
    }

    public String getTablePrefix() {
        return tablePrefix;
    }
}