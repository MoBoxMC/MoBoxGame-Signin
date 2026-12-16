package org.moboxmc.MoBoxGame.Signin.Database;

import org.moboxmc.MoBoxGame.Signin.Config.RewardCatalog;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimGrant;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimPlan;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimStatusUpdate;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimTransactionResult;
import org.moboxmc.MoBoxGame.Signin.Model.SigninTime;
import org.moboxmc.MoBoxGame.Signin.Service.SigninRule;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/**
 * 玩家签到情况与领取记录的 SQLite 仓库。
 *
 * 所有写操作在单个 SQLite 事务中完成；调用方负责把仓库任务放到串行异步执行器。
 */
public final class SigninRepository {
    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_GRANTED = "GRANTED";
    public static final String STATUS_DELIVERY_FAILED = "DELIVERY_FAILED";

    private final SigninDatabase database;

    public SigninRepository(SigninDatabase database) {
        if (database == null) {
            throw new IllegalArgumentException("数据库不能为空");
        }
        this.database = database;
    }

    public SigninData loadPlayerData(UUID playerId,String fallbackName) throws SQLException {
        if (playerId == null) {
            throw new IllegalArgumentException("玩家 UUID 不能为空");
        }
        Connection connection = database.openConnection();
        try {
            SigninRecord record = loadPlayerRecord(connection,playerId,fallbackName);
            List<SigninClaimRow> claims = loadClaims(connection,playerId);
            return new SigninData(record,claims);
        } finally {
            SigninDatabase.closeQuietly(connection);
        }
    }

    public SigninRecord findRecordByName(String playerName) throws SQLException {
        if (playerName == null || playerName.trim().isEmpty()) {
            return null;
        }
        Connection connection = database.openConnection();
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            statement = connection.prepareStatement("SELECT player_uuid, player_name, last_signin_date, "
                    + "streak_days, total_days, updated_at FROM signin_players "
                    + "WHERE player_name = ? COLLATE NOCASE ORDER BY updated_at DESC LIMIT 1");
            statement.setString(1,playerName.trim());
            resultSet = statement.executeQuery();
            if (!resultSet.next()) {
                return null;
            }
            return readRecord(resultSet,playerName.trim());
        } finally {
            closeResultSet(resultSet);
            closeStatement(statement);
            SigninDatabase.closeQuietly(connection);
        }
    }

    public ClaimTransactionResult claim(UUID playerId,String playerName,Instant now,ZoneId zoneId,
                                        LocalTime resetTime,int cycleLength,RewardCatalog catalog)
            throws SQLException {
        if (playerId == null) {
            throw new IllegalArgumentException("玩家 UUID 不能为空");
        }
        LocalDate today = SigninTime.effectiveDate(now,zoneId,resetTime);
        long updatedAt = now.toEpochMilli();
        Connection connection = database.openConnection();
        try {
            connection.setAutoCommit(false);
            SigninRecord current = loadPlayerRecord(connection,playerId,playerName);
            if (current.getLastSigninDate() != null && today.equals(current.getLastSigninDate())) {
                connection.rollback();
                return ClaimTransactionResult.already(current,today);
            }

            Set<Integer> claimedMilestones = loadClaimedMilestoneDays(connection,playerId);
            ClaimPlan plan = SigninRule.plan(current,today,cycleLength,catalog,claimedMilestones);
            SigninRecord updated = new SigninRecord(playerId,playerName,today,
                    plan.getNewStreakDays(),plan.getNewTotalDays(),updatedAt);
            upsertPlayer(connection,updated);
            insertClaims(connection,updated,today,plan.getGrants(),updatedAt);
            connection.commit();
            return ClaimTransactionResult.claimed(updated,today,plan.getGrants());
        } catch (SQLException e) {
            SigninDatabase.rollbackQuietly(connection);
            if (SigninDatabase.isUniqueConstraint(e)) {
                SigninRecord existing = loadStandaloneRecord(playerId,playerName);
                if (existing != null && today.equals(existing.getLastSigninDate())) {
                    return ClaimTransactionResult.already(existing,today);
                }
            }
            throw e;
        } finally {
            SigninDatabase.closeQuietly(connection);
        }
    }

    public int updateClaimStatuses(UUID playerId,List<ClaimStatusUpdate> updates,long updatedAt)
            throws SQLException {
        if (playerId == null) {
            throw new IllegalArgumentException("玩家 UUID 不能为空");
        }
        if (updates == null || updates.isEmpty()) {
            return 0;
        }
        Connection connection = database.openConnection();
        try {
            connection.setAutoCommit(false);
            PreparedStatement statement = null;
            try {
                statement = connection.prepareStatement("UPDATE signin_claims SET status = ?, updated_at = ? "
                        + "WHERE player_uuid = ? AND claim_type = ? AND claim_key = ? AND scope_key = ?");
                for (int i = 0; i < updates.size(); i++) {
                    ClaimStatusUpdate update = updates.get(i);
                    statement.setString(1,update.getStatus());
                    statement.setLong(2,updatedAt);
                    statement.setString(3,playerId.toString());
                    statement.setString(4,update.getClaimType());
                    statement.setString(5,update.getClaimKey());
                    statement.setString(6,update.getScopeKey());
                    statement.addBatch();
                }
                int[] counts = statement.executeBatch();
                connection.commit();
                int total = 0;
                for (int i = 0; i < counts.length; i++) {
                    if (counts[i] > 0) {
                        total += counts[i];
                    }
                }
                return total;
            } finally {
                closeStatement(statement);
            }
        } catch (SQLException e) {
            SigninDatabase.rollbackQuietly(connection);
            throw e;
        } finally {
            SigninDatabase.closeQuietly(connection);
        }
    }

    public boolean resetPlayer(UUID playerId) throws SQLException {
        if (playerId == null) {
            throw new IllegalArgumentException("玩家 UUID 不能为空");
        }
        Connection connection = database.openConnection();
        try {
            connection.setAutoCommit(false);
            PreparedStatement deleteClaims = null;
            PreparedStatement deletePlayer = null;
            try {
                deleteClaims = connection.prepareStatement("DELETE FROM signin_claims WHERE player_uuid = ?");
                deleteClaims.setString(1,playerId.toString());
                int claimsDeleted = deleteClaims.executeUpdate();

                deletePlayer = connection.prepareStatement("DELETE FROM signin_players WHERE player_uuid = ?");
                deletePlayer.setString(1,playerId.toString());
                int playersDeleted = deletePlayer.executeUpdate();
                connection.commit();
                return claimsDeleted > 0 || playersDeleted > 0;
            } finally {
                closeStatement(deleteClaims);
                closeStatement(deletePlayer);
            }
        } catch (SQLException e) {
            SigninDatabase.rollbackQuietly(connection);
            throw e;
        } finally {
            SigninDatabase.closeQuietly(connection);
        }
    }

    public DatabaseStats loadStats(LocalDate today) throws SQLException {
        if (today == null) {
            throw new IllegalArgumentException("统计日期不能为空");
        }
        Connection connection = database.openConnection();
        try {
            long totalPlayers = count(connection,"SELECT COUNT(*) FROM signin_players",null);
            long signedToday = count(connection,
                    "SELECT COUNT(*) FROM signin_players WHERE last_signin_date = ?",today.toString());
            long pendingClaims = count(connection,
                    "SELECT COUNT(*) FROM signin_claims WHERE status = ?",STATUS_PENDING);
            long failedClaims = count(connection,
                    "SELECT COUNT(*) FROM signin_claims WHERE status = ?",STATUS_DELIVERY_FAILED);
            return new DatabaseStats(totalPlayers,signedToday,pendingClaims,failedClaims);
        } finally {
            SigninDatabase.closeQuietly(connection);
        }
    }

    private SigninRecord loadStandaloneRecord(UUID playerId,String fallbackName) throws SQLException {
        Connection connection = database.openConnection();
        try {
            return loadPlayerRecord(connection,playerId,fallbackName);
        } finally {
            SigninDatabase.closeQuietly(connection);
        }
    }

    private static SigninRecord loadPlayerRecord(Connection connection,UUID playerId,String fallbackName)
            throws SQLException {
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            statement = connection.prepareStatement("SELECT player_uuid, player_name, last_signin_date, "
                    + "streak_days, total_days, updated_at FROM signin_players WHERE player_uuid = ?");
            statement.setString(1,playerId.toString());
            resultSet = statement.executeQuery();
            if (resultSet.next()) {
                return readRecord(resultSet,fallbackName);
            }
            return SigninRecord.empty(playerId,fallbackName == null ? "" : fallbackName);
        } finally {
            closeResultSet(resultSet);
            closeStatement(statement);
        }
    }

    private static SigninRecord readRecord(ResultSet resultSet,String fallbackName) throws SQLException {
        UUID playerId;
        try {
            playerId = UUID.fromString(resultSet.getString("player_uuid"));
        } catch (IllegalArgumentException e) {
            throw new SQLException("数据库中的玩家 UUID 无效",e);
        }
        String name = resultSet.getString("player_name");
        if (name == null || name.trim().isEmpty()) {
            name = fallbackName == null ? "" : fallbackName;
        }
        LocalDate lastDate = parseDate(resultSet.getString("last_signin_date"));
        return new SigninRecord(playerId,name,lastDate,resultSet.getInt("streak_days"),
                resultSet.getInt("total_days"),resultSet.getLong("updated_at"));
    }

    private static List<SigninClaimRow> loadClaims(Connection connection,UUID playerId) throws SQLException {
        List<SigninClaimRow> rows = new ArrayList<SigninClaimRow>();
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            statement = connection.prepareStatement("SELECT claim_type, claim_key, scope_key, signin_date, status "
                    + "FROM signin_claims WHERE player_uuid = ? ORDER BY id ASC");
            statement.setString(1,playerId.toString());
            resultSet = statement.executeQuery();
            while (resultSet.next()) {
                rows.add(new SigninClaimRow(resultSet.getString("claim_type"),
                        resultSet.getString("claim_key"),resultSet.getString("scope_key"),
                        resultSet.getString("signin_date"),resultSet.getString("status")));
            }
            return rows;
        } finally {
            closeResultSet(resultSet);
            closeStatement(statement);
        }
    }

    private static Set<Integer> loadClaimedMilestoneDays(Connection connection,UUID playerId) throws SQLException {
        Set<Integer> days = new HashSet<Integer>();
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            statement = connection.prepareStatement("SELECT claim_key FROM signin_claims "
                    + "WHERE player_uuid = ? AND claim_type = ?");
            statement.setString(1,playerId.toString());
            statement.setString(2,ClaimGrant.TYPE_MILESTONE);
            resultSet = statement.executeQuery();
            while (resultSet.next()) {
                String key = resultSet.getString("claim_key");
                if (key != null && key.startsWith("milestone-")) {
                    try {
                        days.add(Integer.valueOf(Integer.parseInt(key.substring("milestone-".length()))));
                    } catch (NumberFormatException ignored) {
                        //损坏的旧键不参与里程碑重复判断
                    }
                }
            }
            return days;
        } finally {
            closeResultSet(resultSet);
            closeStatement(statement);
        }
    }

    private static void upsertPlayer(Connection connection,SigninRecord record) throws SQLException {
        PreparedStatement statement = null;
        try {
            statement = connection.prepareStatement("INSERT INTO signin_players "
                    + "(player_uuid, player_name, last_signin_date, streak_days, total_days, updated_at) "
                    + "VALUES (?, ?, ?, ?, ?, ?) "
                    + "ON CONFLICT(player_uuid) DO UPDATE SET "
                    + "player_name = excluded.player_name, "
                    + "last_signin_date = excluded.last_signin_date, "
                    + "streak_days = excluded.streak_days, "
                    + "total_days = excluded.total_days, "
                    + "updated_at = excluded.updated_at");
            statement.setString(1,record.getPlayerId().toString());
            statement.setString(2,record.getPlayerName());
            statement.setString(3,record.getLastSigninDate().toString());
            statement.setInt(4,record.getStreakDays());
            statement.setInt(5,record.getTotalDays());
            statement.setLong(6,record.getUpdatedAt());
            statement.executeUpdate();
        } finally {
            closeStatement(statement);
        }
    }

    private static void insertClaims(Connection connection,SigninRecord record,LocalDate today,
                                     List<ClaimGrant> grants,long updatedAt) throws SQLException {
        if (grants.isEmpty()) {
            return;
        }
        PreparedStatement statement = null;
        try {
            statement = connection.prepareStatement("INSERT INTO signin_claims "
                    + "(player_uuid, player_name, signin_date, claim_type, claim_key, scope_key, "
                    + "reward_name, status, created_at, updated_at) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)");
            for (int i = 0; i < grants.size(); i++) {
                ClaimGrant grant = grants.get(i);
                statement.setString(1,record.getPlayerId().toString());
                statement.setString(2,record.getPlayerName());
                statement.setString(3,today.toString());
                statement.setString(4,grant.getClaimType());
                statement.setString(5,grant.getClaimKey());
                statement.setString(6,grant.getScopeKey());
                statement.setString(7,grant.getReward().getDisplayName());
                statement.setString(8,STATUS_PENDING);
                statement.setLong(9,updatedAt);
                statement.setLong(10,updatedAt);
                statement.addBatch();
            }
            statement.executeBatch();
        } finally {
            closeStatement(statement);
        }
    }

    private static long count(Connection connection,String sql,String parameter) throws SQLException {
        PreparedStatement statement = null;
        ResultSet resultSet = null;
        try {
            statement = connection.prepareStatement(sql);
            if (parameter != null) {
                statement.setString(1,parameter);
            }
            resultSet = statement.executeQuery();
            return resultSet.next() ? resultSet.getLong(1) : 0L;
        } finally {
            closeResultSet(resultSet);
            closeStatement(statement);
        }
    }

    private static LocalDate parseDate(String text) throws SQLException {
        if (text == null || text.trim().isEmpty()) {
            return null;
        }
        try {
            return LocalDate.parse(text.trim());
        } catch (DateTimeParseException e) {
            throw new SQLException("数据库中的签到日期无效：" + text,e);
        }
    }

    private static void closeResultSet(ResultSet resultSet) {
        if (resultSet != null) {
            try {
                resultSet.close();
            } catch (SQLException ignored) {
                //关闭失败不回抛
            }
        }
    }

    private static void closeStatement(Statement statement) {
        if (statement != null) {
            try {
                statement.close();
            } catch (SQLException ignored) {
                //关闭失败不回抛
            }
        }
    }
}
