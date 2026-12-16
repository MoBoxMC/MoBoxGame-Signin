package org.moboxmc.MoBoxGame.Signin.Database;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Test;
import org.moboxmc.MoBoxGame.Signin.API.SigninApiService;
import org.moboxmc.MoBoxGame.Signin.API.SigninStatus;
import org.moboxmc.MoBoxGame.Signin.Config.SigninSettings;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimGrant;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimStatusUpdate;
import org.moboxmc.MoBoxGame.Signin.Model.ClaimTransactionResult;
import org.moboxmc.MoBoxGame.Signin.Service.DatabaseExecutor;
import org.moboxmc.MoBoxGame.Signin.TestFixtures;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

public class SigninRepositoryTest {
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    private static final UUID PLAYER = UUID.fromString("12345678-1234-5678-9abc-123456789abc");

    private static SqliteDriverLoader driverLoader;
    private static Path loaderDirectory;
    private static SigninSettings settings;

    @BeforeClass
    public static void setUpClass() throws Exception {
        loaderDirectory = Files.createTempDirectory("signin-driver-");
        driverLoader = SqliteDriverLoader.load(loaderDirectory,SigninRepositoryTest.class.getClassLoader());
        settings = TestFixtures.defaultSettings();
    }

    @AfterClass
    public static void tearDownClass() {
        if (driverLoader != null) {
            driverLoader.close();
        }
        TestFixtures.deleteRecursively(loaderDirectory);
    }

    @Test
    public void embeddedDriverExtractsVerifiedJar() {
        Path jar = loaderDirectory.resolve("lib").resolve("sqlite-jdbc-3.34.0.jar");
        assertTrue(Files.isRegularFile(jar));
        try {
            assertTrue(Files.size(jar) > 1000000L);
        } catch (Exception e) {
            throw new AssertionError(e);
        }
        assertEquals("3.34",driverLoader.getDriverVersion());
    }

    @Test
    public void schemaContainsRequiredColumnsAndUniqueClaimIndex() throws Exception {
        TestDatabase fixture = openDatabase();
        try {
            Set<String> playerColumns = tableColumns(fixture.database,"signin_players");
            assertTrue(playerColumns.contains("player_uuid"));
            assertTrue(playerColumns.contains("player_name"));
            assertTrue(playerColumns.contains("last_signin_date"));
            assertTrue(playerColumns.contains("streak_days"));
            assertTrue(playerColumns.contains("total_days"));
            assertTrue(playerColumns.contains("updated_at"));

            Set<String> claimColumns = tableColumns(fixture.database,"signin_claims");
            assertTrue(claimColumns.contains("signin_date"));
            assertTrue(claimColumns.contains("claim_type"));
            assertTrue(claimColumns.contains("claim_key"));
            assertTrue(claimColumns.contains("scope_key"));
            assertTrue(claimColumns.contains("status"));

            assertTrue(hasUniqueIndex(fixture.database,"signin_claims",
                    new String[]{"player_uuid","claim_type","claim_key","scope_key"}));
            assertEquals("wal",journalMode(fixture.database));
        } finally {
            fixture.close();
        }
    }

    @Test
    public void claimIsIdempotentPerDayAndStatusesCanBeUpdated() throws Exception {
        TestDatabase fixture = openDatabase();
        try {
            Instant now = noon(2026,12,16);
            ClaimTransactionResult first = fixture.repository.claim(PLAYER,"Alice",now,SHANGHAI,
                    settings.getResetTime(),settings.getRewards().getCycleLength(),settings.getRewards());
            assertFalse(first.isAlreadySigned());
            assertEquals(1,first.getRecord().getStreakDays());
            assertEquals(1,first.getRecord().getTotalDays());
            assertEquals(2,first.getGrants().size());

            SigninData data = fixture.repository.loadPlayerData(PLAYER,"");
            assertEquals("Alice",data.getRecord().getPlayerName());
            assertEquals(2,data.getClaims().size());
            assertEquals(SigninRepository.STATUS_PENDING,data.getClaims().get(0).getStatus());
            assertEquals(PLAYER,fixture.repository.findRecordByName("alice").getPlayerId());

            List<ClaimStatusUpdate> updates = new ArrayList<ClaimStatusUpdate>();
            for (int i = 0; i < first.getGrants().size(); i++) {
                updates.add(new ClaimStatusUpdate(first.getGrants().get(i),SigninRepository.STATUS_GRANTED));
            }
            assertEquals(2,fixture.repository.updateClaimStatuses(PLAYER,updates,101L));
            SigninData updated = fixture.repository.loadPlayerData(PLAYER,"");
            for (int i = 0; i < updated.getClaims().size(); i++) {
                assertEquals(SigninRepository.STATUS_GRANTED,updated.getClaims().get(i).getStatus());
            }

            ClaimTransactionResult duplicate = fixture.repository.claim(PLAYER,"Alice",now.plusSeconds(60),SHANGHAI,
                    settings.getResetTime(),settings.getRewards().getCycleLength(),settings.getRewards());
            assertTrue(duplicate.isAlreadySigned());
            assertEquals(0,duplicate.getGrants().size());
            assertEquals(1,duplicate.getRecord().getTotalDays());

            DatabaseStats stats = fixture.repository.loadStats(LocalDate.of(2026,12,16));
            assertEquals(1L,stats.getTotalPlayers());
            assertEquals(1L,stats.getSignedToday());
            assertEquals(0L,stats.getPendingClaims());
            assertEquals(0L,stats.getFailedClaims());
        } finally {
            fixture.close();
        }
    }

    @Test
    public void consecutiveDaysGenerateCycleAndMilestoneClaimsOnce() throws Exception {
        TestDatabase fixture = openDatabase();
        try {
            boolean sawDaySevenMilestone = false;
            boolean sawSecondCycle = false;
            for (int i = 0; i < 8; i++) {
                LocalDate date = LocalDate.of(2026,12,1).plusDays(i);
                ClaimTransactionResult result = fixture.repository.claim(PLAYER,"Alice",instantOf(date,12),
                        SHANGHAI,settings.getResetTime(),settings.getRewards().getCycleLength(),
                        settings.getRewards());
                assertFalse(result.isAlreadySigned());
                for (int g = 0; g < result.getGrants().size(); g++) {
                    ClaimGrant grant = result.getGrants().get(g);
                    if (date.equals(LocalDate.of(2026,12,7))
                            && ClaimGrant.TYPE_MILESTONE.equals(grant.getClaimType())
                            && "milestone-7".equals(grant.getClaimKey())) {
                        sawDaySevenMilestone = true;
                    }
                    if (i == 7 && ClaimGrant.TYPE_CYCLE.equals(grant.getClaimType())
                            && "day-1".equals(grant.getClaimKey())
                            && "cycle-2026-12-08".equals(grant.getScopeKey())) {
                        sawSecondCycle = true;
                    }
                }
            }
            assertTrue(sawDaySevenMilestone);
            assertTrue(sawSecondCycle);
            SigninData data = fixture.repository.loadPlayerData(PLAYER,"");
            assertEquals(8,data.getRecord().getStreakDays());
            assertEquals(8,data.getRecord().getTotalDays());
            assertEquals(17,data.getClaims().size());
            int milestoneSevenCount = 0;
            for (int i = 0; i < data.getClaims().size(); i++) {
                SigninClaimRow row = data.getClaims().get(i);
                if (ClaimGrant.TYPE_MILESTONE.equals(row.getClaimType())
                        && "milestone-7".equals(row.getClaimKey())) {
                    milestoneSevenCount++;
                }
            }
            assertEquals(1,milestoneSevenCount);
        } finally {
            fixture.close();
        }
    }

    @Test
    public void gapRestartDoesNotCollideWithOldCycleClaims() throws Exception {
        TestDatabase fixture = openDatabase();
        try {
            fixture.repository.claim(PLAYER,"Alice",instantOf(LocalDate.of(2026,12,1),12),SHANGHAI,
                    settings.getResetTime(),settings.getRewards().getCycleLength(),settings.getRewards());
            fixture.repository.claim(PLAYER,"Alice",instantOf(LocalDate.of(2026,12,2),12),SHANGHAI,
                    settings.getResetTime(),settings.getRewards().getCycleLength(),settings.getRewards());
            fixture.repository.claim(PLAYER,"Alice",instantOf(LocalDate.of(2026,12,3),12),SHANGHAI,
                    settings.getResetTime(),settings.getRewards().getCycleLength(),settings.getRewards());

            ClaimTransactionResult restart = fixture.repository.claim(PLAYER,"Alice",
                    instantOf(LocalDate.of(2026,12,5),12),SHANGHAI,settings.getResetTime(),
                    settings.getRewards().getCycleLength(),settings.getRewards());
            assertFalse(restart.isAlreadySigned());
            assertEquals(1,restart.getRecord().getStreakDays());
            assertEquals(4,restart.getRecord().getTotalDays());
            boolean sawNewCycle = false;
            for (int i = 0; i < restart.getGrants().size(); i++) {
                ClaimGrant grant = restart.getGrants().get(i);
                if (ClaimGrant.TYPE_CYCLE.equals(grant.getClaimType())
                        && "day-1".equals(grant.getClaimKey())
                        && "cycle-2026-12-05".equals(grant.getScopeKey())) {
                    sawNewCycle = true;
                }
            }
            assertTrue(sawNewCycle);
        } finally {
            fixture.close();
        }
    }
    @Test
    public void serialExecutorCollapsesConcurrentClicksToOneClaim() throws Exception {
        TestDatabase fixture = openDatabase();
        DatabaseExecutor executor = new DatabaseExecutor(128,"signin-test-db");
        try {
            final Instant now = noon(2026,12,16);
            List<CompletableFuture<ClaimTransactionResult>> futures =
                    new ArrayList<CompletableFuture<ClaimTransactionResult>>();
            for (int i = 0; i < 20; i++) {
                futures.add(executor.submit(new Callable<ClaimTransactionResult>() {
                    @Override
                    public ClaimTransactionResult call() throws Exception {
                        return fixture.repository.claim(PLAYER,"Alice",now,SHANGHAI,
                                settings.getResetTime(),settings.getRewards().getCycleLength(),
                                settings.getRewards());
                    }
                }));
            }
            int committed = 0;
            int duplicates = 0;
            for (int i = 0; i < futures.size(); i++) {
                ClaimTransactionResult result = futures.get(i).get(5,TimeUnit.SECONDS);
                if (result.isAlreadySigned()) {
                    duplicates++;
                } else {
                    committed++;
                }
            }
            assertEquals(1,committed);
            assertEquals(19,duplicates);
            assertEquals(2,fixture.repository.loadPlayerData(PLAYER,"").getClaims().size());
        } finally {
            executor.shutdown(5000L);
            fixture.close();
        }
    }

    @Test
    public void resetClearsPlayerAndClaims() throws Exception {
        TestDatabase fixture = openDatabase();
        try {
            fixture.repository.claim(PLAYER,"Alice",noon(2026,12,16),SHANGHAI,
                    settings.getResetTime(),settings.getRewards().getCycleLength(),settings.getRewards());
            assertTrue(fixture.repository.resetPlayer(PLAYER));
            SigninData data = fixture.repository.loadPlayerData(PLAYER,"Fallback");
            assertEquals(0,data.getRecord().getStreakDays());
            assertEquals(0,data.getRecord().getTotalDays());
            assertEquals(0,data.getClaims().size());
            assertNull(fixture.repository.findRecordByName("Alice"));
            assertFalse(fixture.repository.resetPlayer(PLAYER));
        } finally {
            fixture.close();
        }
    }

    @Test
    public void apiServiceQueriesAndResetsAsynchronously() throws Exception {
        TestDatabase fixture = openDatabase();
        final DatabaseExecutor executor = new DatabaseExecutor(64,"signin-api-test");
        try {
            SigninApiService api = new SigninApiService(fixture.repository,executor,
                    new Supplier<SigninSettings>() {
                        @Override
                        public SigninSettings get() {
                            return settings;
                        }
                    });
            api.setReady(true);
            assertTrue(api.isReady());
            assertEquals("1.0",api.getApiVersion());

            UUID newPlayer = UUID.fromString("99999999-8888-7777-6666-555555555555");
            SigninStatus empty = api.getStatus(newPlayer).get(5,TimeUnit.SECONDS);
            assertEquals(0,empty.getStreakDays());
            assertFalse(empty.isSignedToday());

            fixture.repository.claim(newPlayer,"Bob",Instant.now(),SHANGHAI,
                    settings.getResetTime(),settings.getRewards().getCycleLength(),settings.getRewards());
            assertEquals(Integer.valueOf(1),api.getStreakDays(newPlayer).get(5,TimeUnit.SECONDS));
            assertEquals(Boolean.TRUE,api.hasSignedToday(newPlayer).get(5,TimeUnit.SECONDS));
            SigninStatus status = api.getStatus(newPlayer).get(5,TimeUnit.SECONDS);
            assertEquals(1,status.getTotalDays());
            assertTrue(status.hasSignedToday());

            assertEquals(Boolean.TRUE,api.resetPlayer(newPlayer).get(5,TimeUnit.SECONDS));
            assertEquals(Boolean.FALSE,api.hasSignedToday(newPlayer).get(5,TimeUnit.SECONDS));
            assertEquals(Boolean.FALSE,api.resetPlayer(newPlayer).get(5,TimeUnit.SECONDS));
        } finally {
            executor.shutdown(5000L);
            fixture.close();
        }
    }

    private static TestDatabase openDatabase() throws Exception {
        Path directory = Files.createTempDirectory("signin-db-test-");
        SigninDatabase database = new SigninDatabase(directory.resolve("data").resolve("signin.db"),
                5000,driverLoader);
        database.initialize();
        return new TestDatabase(directory,database,new SigninRepository(database));
    }

    private static Set<String> tableColumns(SigninDatabase database,String table) throws Exception {
        Set<String> columns = new HashSet<String>();
        java.sql.Connection connection = database.openConnection();
        java.sql.Statement statement = null;
        java.sql.ResultSet resultSet = null;
        try {
            statement = connection.createStatement();
            resultSet = statement.executeQuery("PRAGMA table_info(" + table + ")");
            while (resultSet.next()) {
                columns.add(resultSet.getString("name"));
            }
            return columns;
        } finally {
            if (resultSet != null) {
                resultSet.close();
            }
            if (statement != null) {
                statement.close();
            }
            connection.close();
        }
    }

    private static boolean hasUniqueIndex(SigninDatabase database,String table,String[] expectedColumns)
            throws Exception {
        Set<String> expected = new HashSet<String>();
        Collections.addAll(expected,expectedColumns);
        java.sql.Connection connection = database.openConnection();
        java.sql.Statement statement = null;
        java.sql.ResultSet indexes = null;
        try {
            statement = connection.createStatement();
            indexes = statement.executeQuery("PRAGMA index_list(" + table + ")");
            while (indexes.next()) {
                if (indexes.getInt("unique") != 1) {
                    continue;
                }
                String indexName = indexes.getString("name");
                Set<String> columns = new HashSet<String>();
                java.sql.ResultSet info = statement.executeQuery("PRAGMA index_info('"
                        + indexName.replace("'","''") + "')");
                try {
                    while (info.next()) {
                        columns.add(info.getString("name"));
                    }
                } finally {
                    info.close();
                }
                if (expected.equals(columns)) {
                    return true;
                }
            }
            return false;
        } finally {
            if (indexes != null) {
                indexes.close();
            }
            if (statement != null) {
                statement.close();
            }
            connection.close();
        }
    }

    private static String journalMode(SigninDatabase database) throws Exception {
        java.sql.Connection connection = database.openConnection();
        java.sql.Statement statement = null;
        java.sql.ResultSet resultSet = null;
        try {
            statement = connection.createStatement();
            resultSet = statement.executeQuery("PRAGMA journal_mode");
            return resultSet.next() ? resultSet.getString(1).toLowerCase() : "";
        } finally {
            if (resultSet != null) {
                resultSet.close();
            }
            if (statement != null) {
                statement.close();
            }
            connection.close();
        }
    }

    private static Instant noon(int year,int month,int day) {
        return LocalDateTime.of(year,month,day,12,12).atZone(SHANGHAI).toInstant();
    }

    private static Instant instantOf(LocalDate date,int hour) {
        return LocalDateTime.of(date.getYear(),date.getMonthValue(),date.getDayOfMonth(),hour,12)
                .atZone(SHANGHAI).toInstant();
    }

    private static final class TestDatabase {
        private final Path directory;
        private final SigninDatabase database;
        private final SigninRepository repository;

        private TestDatabase(Path directory,SigninDatabase database,SigninRepository repository) {
            this.directory = directory;
            this.database = database;
            this.repository = repository;
        }

        private void close() {
            TestFixtures.deleteRecursively(directory);
        }
    }
}