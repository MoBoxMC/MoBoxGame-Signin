package org.moboxmc.MoBoxGame.Signin.Database;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * SQLite 连接入口与自动建表。
 */
public final class SigninDatabase {
    private final Path databasePath;
    private final int busyTimeoutMillis;
    private final SqliteDriverLoader driverLoader;

    public SigninDatabase(Path databasePath,int busyTimeoutMillis,SqliteDriverLoader driverLoader) {
        if (databasePath == null) {
            throw new IllegalArgumentException("数据库路径不能为空");
        }
        if (driverLoader == null) {
            throw new IllegalArgumentException("SQLite 驱动加载器不能为空");
        }
        this.databasePath = databasePath.toAbsolutePath().normalize();
        this.busyTimeoutMillis = busyTimeoutMillis;
        this.driverLoader = driverLoader;
    }

    public void initialize() throws SQLException {
        Path parent = databasePath.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new SQLException("创建数据库目录失败：" + parent,e);
            }
        }
        Connection connection = openConnection();
        Statement statement = null;
        try {
            statement = connection.createStatement();
            statement.execute("CREATE TABLE IF NOT EXISTS signin_players ("
                    + "player_uuid TEXT NOT NULL PRIMARY KEY,"
                    + "player_name TEXT NOT NULL,"
                    + "last_signin_date TEXT NOT NULL,"
                    + "streak_days INTEGER NOT NULL DEFAULT 0 CHECK(streak_days >= 0),"
                    + "total_days INTEGER NOT NULL DEFAULT 0 CHECK(total_days >= 0),"
                    + "updated_at INTEGER NOT NULL"
                    + ")");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_signin_players_name "
                    + "ON signin_players(player_name COLLATE NOCASE)");
            statement.execute("CREATE TABLE IF NOT EXISTS signin_claims ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT,"
                    + "player_uuid TEXT NOT NULL,"
                    + "player_name TEXT NOT NULL,"
                    + "signin_date TEXT NOT NULL,"
                    + "claim_type TEXT NOT NULL,"
                    + "claim_key TEXT NOT NULL,"
                    + "scope_key TEXT NOT NULL,"
                    + "reward_name TEXT NOT NULL,"
                    + "status TEXT NOT NULL,"
                    + "created_at INTEGER NOT NULL,"
                    + "updated_at INTEGER NOT NULL,"
                    + "FOREIGN KEY(player_uuid) REFERENCES signin_players(player_uuid) ON DELETE CASCADE,"
                    + "UNIQUE(player_uuid, claim_type, claim_key, scope_key)"
                    + ")");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_signin_claims_player_date "
                    + "ON signin_claims(player_uuid, signin_date)");
            statement.execute("CREATE INDEX IF NOT EXISTS idx_signin_claims_status "
                    + "ON signin_claims(status)");
        } finally {
            closeQuietly(statement);
            closeQuietly(connection);
        }
    }

    public Connection openConnection() throws SQLException {
        return driverLoader.connect(databasePath,busyTimeoutMillis);
    }

    public Path getDatabasePath() {
        return databasePath;
    }

    public static boolean isUniqueConstraint(SQLException exception) {
        if (exception == null) {
            return false;
        }
        String message = exception.getMessage();
        if (exception.getErrorCode() == 19 && message != null
                && message.toUpperCase().contains("UNIQUE")) {
            return true;
        }
        return message != null && message.toUpperCase().contains("UNIQUE CONSTRAINT FAILED");
    }

    public static void closeQuietly(Connection connection) {
        if (connection != null) {
            try {
                connection.close();
            } catch (SQLException ignored) {
                //关闭失败不回抛
            }
        }
    }

    public static void closeQuietly(Statement statement) {
        if (statement != null) {
            try {
                statement.close();
            } catch (SQLException ignored) {
                //关闭失败不回抛
            }
        }
    }

    public static void rollbackQuietly(Connection connection) {
        if (connection != null) {
            try {
                if (!connection.getAutoCommit()) {
                    connection.rollback();
                }
            } catch (SQLException ignored) {
                //回滚失败由外层日志记录原始异常
            }
        }
    }
}
