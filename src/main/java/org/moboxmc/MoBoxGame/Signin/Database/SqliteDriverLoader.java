package org.moboxmc.MoBoxGame.Signin.Database;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.sql.Connection;
import java.sql.Driver;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Properties;

/**
 * 以独立类加载器安全加载内嵌 SQLite JDBC。
 *
 * 插件 JAR 内嵌 sqlite-jdbc 原始 JAR，首次运行释放到 data/lib 并校验 SHA-256；
 * 驱动类只从隔离的 URLClassLoader 加载，避免与其他插件或服务端的 SQLite 版本冲突。
 */
public final class SqliteDriverLoader {
    private static final String RESOURCE = "moboxgame/signin/lib/sqlite-jdbc-3.34.0.jar";
    private static final String FILE_NAME = "sqlite-jdbc-3.34.0.jar";
    private static final int BUFFER_SIZE = 8192;

    private final URLClassLoader classLoader;
    private final Driver driver;

    private SqliteDriverLoader(URLClassLoader classLoader,Driver driver) {
        this.classLoader = classLoader;
        this.driver = driver;
    }

    public static SqliteDriverLoader load(Path dataFolder,ClassLoader resourceLoader) throws IOException {
        if (dataFolder == null) {
            throw new IllegalArgumentException("数据目录不能为空");
        }
        ClassLoader sourceLoader = resourceLoader == null ? SqliteDriverLoader.class.getClassLoader() : resourceLoader;
        URL resource = sourceLoader.getResource(RESOURCE);
        if (resource == null) {
            throw new IOException("找不到内嵌 SQLite JDBC 资源：" + RESOURCE);
        }
        Path libDir = dataFolder.toAbsolutePath().normalize().resolve("lib");
        Files.createDirectories(libDir);
        Path target = libDir.resolve(FILE_NAME);
        extractVerified(resource,target,libDir);

        ChildFirstSqliteClassLoader loader = new ChildFirstSqliteClassLoader(
                new URL[]{target.toUri().toURL()},sourceLoader);
        try {
            Class<?> driverClass = Class.forName("org.sqlite.JDBC",true,loader);
            Object instance = driverClass.getDeclaredConstructor().newInstance();
            if (!(instance instanceof Driver)) {
                throw new IOException("内嵌 SQLite JDBC 未提供 java.sql.Driver 实现");
            }
            return new SqliteDriverLoader(loader,(Driver) instance);
        } catch (IOException e) {
            closeQuietly(loader);
            throw e;
        } catch (Exception e) {
            closeQuietly(loader);
            throw new IOException("加载内嵌 SQLite JDBC 失败",e);
        }
    }

    private static void extractVerified(URL resource,Path target,Path libDir) throws IOException {
        Path temporary = Files.createTempFile(libDir,"sqlite-jdbc-",".tmp");
        String sourceDigest;
        InputStream input = null;
        OutputStream output = null;
        try {
            input = resource.openStream();
            output = Files.newOutputStream(temporary);
            MessageDigest digest = newSha256();
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = input.read(buffer)) != -1) {
                output.write(buffer,0,read);
                digest.update(buffer,0,read);
            }
            output.flush();
            sourceDigest = toHex(digest.digest());
        } finally {
            closeQuietly(input);
            closeQuietly(output);
        }

        if (Files.exists(target) && sourceDigest.equals(digestFile(target))) {
            Files.deleteIfExists(temporary);
            return;
        }
        try {
            Files.move(temporary,target,StandardCopyOption.REPLACE_EXISTING,StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(temporary,target,StandardCopyOption.REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    private static String digestFile(Path file) throws IOException {
        InputStream input = null;
        try {
            input = Files.newInputStream(file);
            MessageDigest digest = newSha256();
            byte[] buffer = new byte[BUFFER_SIZE];
            int read;
            while ((read = input.read(buffer)) != -1) {
                digest.update(buffer,0,read);
            }
            return toHex(digest.digest());
        } finally {
            closeQuietly(input);
        }
    }

    private static MessageDigest newSha256() {
        try {
            return MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("JDK 缺少 SHA-256 实现",e);
        }
    }

    private static String toHex(byte[] bytes) {
        StringBuilder builder = new StringBuilder(bytes.length * 2);
        for (int i = 0; i < bytes.length; i++) {
            int value = bytes[i] & 0xFF;
            if (value < 16) {
                builder.append('0');
            }
            builder.append(Integer.toHexString(value));
        }
        return builder.toString();
    }

    public Connection connect(Path databasePath,int busyTimeoutMillis) throws SQLException {
        if (databasePath == null) {
            throw new IllegalArgumentException("数据库路径不能为空");
        }
        if (busyTimeoutMillis < 1000 || busyTimeoutMillis > 60000) {
            throw new IllegalArgumentException("SQLite 超时必须在 1000 到 60000 毫秒之间");
        }
        Path normalized = databasePath.toAbsolutePath().normalize();
        Path parent = normalized.getParent();
        if (parent != null) {
            try {
                Files.createDirectories(parent);
            } catch (IOException e) {
                throw new SQLException("创建 SQLite 数据目录失败：" + parent,e);
            }
        }

        Properties properties = new Properties();
        properties.setProperty("busy_timeout",String.valueOf(busyTimeoutMillis));
        properties.setProperty("journal_mode","WAL");
        properties.setProperty("synchronous","NORMAL");
        properties.setProperty("foreign_keys","true");

        String url = "jdbc:sqlite:" + normalized.toString().replace('\\','/');
        ClassLoader previous = Thread.currentThread().getContextClassLoader();
        Thread.currentThread().setContextClassLoader(classLoader);
        Connection connection = null;
        try {
            connection = driver.connect(url,properties);
            if (connection == null) {
                throw new SQLException("内嵌 SQLite JDBC 不接受连接地址：" + url);
            }
            configure(connection,busyTimeoutMillis);
            return connection;
        } catch (SQLException e) {
            SigninDatabase.closeQuietly(connection);
            throw e;
        } finally {
            Thread.currentThread().setContextClassLoader(previous);
        }
    }

    private static void configure(Connection connection,int busyTimeoutMillis) throws SQLException {
        Statement statement = null;
        try {
            statement = connection.createStatement();
            statement.execute("PRAGMA busy_timeout = " + busyTimeoutMillis);
            statement.execute("PRAGMA journal_mode = WAL");
            statement.execute("PRAGMA synchronous = NORMAL");
            statement.execute("PRAGMA foreign_keys = ON");
        } finally {
            SigninDatabase.closeQuietly(statement);
        }
    }

    public String getDriverVersion() {
        return driver.getMajorVersion() + "." + driver.getMinorVersion();
    }

    public void close() {
        closeQuietly(classLoader);
    }

    private static void closeQuietly(URLClassLoader loader) {
        if (loader != null) {
            try {
                loader.close();
            } catch (IOException ignored) {
                //关闭失败不影响关服流程
            }
        }
    }

    private static void closeQuietly(InputStream input) {
        if (input != null) {
            try {
                input.close();
            } catch (IOException ignored) {
                //关闭失败不覆盖原始异常
            }
        }
    }

    private static void closeQuietly(OutputStream output) {
        if (output != null) {
            try {
                output.close();
            } catch (IOException ignored) {
                //关闭失败不覆盖原始异常
            }
        }
    }

    private static final class ChildFirstSqliteClassLoader extends URLClassLoader {
        private ChildFirstSqliteClassLoader(URL[] urls,ClassLoader parent) {
            super(urls,parent);
        }

        @Override
        protected Class<?> loadClass(String name,boolean resolve) throws ClassNotFoundException {
            if (!name.startsWith("org.sqlite.")) {
                return super.loadClass(name,resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                if (loaded == null) {
                    try {
                        loaded = findClass(name);
                    } catch (ClassNotFoundException e) {
                        loaded = super.loadClass(name,false);
                    }
                }
                if (resolve) {
                    resolveClass(loaded);
                }
                return loaded;
            }
        }
    }
}
