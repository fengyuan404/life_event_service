package com.lifeevent.service.support;

import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.support.EncodedResource;
import org.springframework.jdbc.datasource.init.ScriptUtils;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 集成测试数据库管理：每次 JVM 启动后重建独立的测试库并执行 DDL。
 *
 * <p>使用本机 MySQL 的独立库 {@code life_event_service_test}，与演示库 {@code life_event_service} 完全隔离。
 * 连接参数沿用后端配置口径：环境变量 {@code DB_USERNAME} / {@code DB_PASSWORD}，缺省 root / 123456。
 *
 * <p>表结构来源为 classpath 的 {@code db/test-schema.sql}（从主 SQL 脚本裁剪的 DDL 段），不加载种子数据，
 * 保证「空表 + 每个测试自建数据」的确定性基线。
 */
public final class TestDatabase {

    /** 测试库名，与演示库 life_event_service 隔离，禁止修改为演示库名。 */
    public static final String DB_NAME = "life_event_service_test";

    private static final String HOST = System.getenv().getOrDefault("DB_HOST", "localhost");
    private static final String PORT = System.getenv().getOrDefault("DB_PORT", "3306");
    private static final String USERNAME = System.getenv().getOrDefault("DB_USERNAME", "root");
    private static final String PASSWORD = System.getenv().getOrDefault("DB_PASSWORD", "123456");

    private static final String PARAMS =
            "?useUnicode=true&characterEncoding=utf8&serverTimezone=Asia/Shanghai"
                    + "&allowPublicKeyRetrieval=true&useSSL=false";

    private static boolean ready;

    private TestDatabase() {
    }

    public static String jdbcUrl() {
        return "jdbc:mysql://" + HOST + ":" + PORT + "/" + DB_NAME + PARAMS;
    }

    public static String username() {
        return USERNAME;
    }

    public static String password() {
        return PASSWORD;
    }

    /**
     * 重建测试库并执行 DDL，进程内只执行一次。
     * 失败时不置位 ready，下一个测试类会重新尝试，避免「库建失败后所有测试都跑在坏状态上」。
     */
    public static synchronized void ensureReady() {
        if (ready) {
            return;
        }
        recreateDatabase();
        applySchema();
        ready = true;
    }

    private static void recreateDatabase() {
        String serverUrl = "jdbc:mysql://" + HOST + ":" + PORT + "/" + PARAMS;
        try (Connection connection = DriverManager.getConnection(serverUrl, USERNAME, PASSWORD);
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + DB_NAME);
            statement.execute("CREATE DATABASE " + DB_NAME
                    + " DEFAULT CHARACTER SET utf8mb4 DEFAULT COLLATE utf8mb4_0900_ai_ci");
        } catch (SQLException ex) {
            throw new IllegalStateException(
                    "无法连接本机 MySQL 创建测试库 " + DB_NAME + "，请确认 MySQL 已启动且 "
                            + "DB_USERNAME/DB_PASSWORD 正确（当前用户：" + USERNAME + "）", ex);
        }
    }

    private static void applySchema() {
        try (Connection connection = DriverManager.getConnection(jdbcUrl(), USERNAME, PASSWORD)) {
            ScriptUtils.executeSqlScript(connection,
                    new EncodedResource(new ClassPathResource("db/test-schema.sql"), StandardCharsets.UTF_8));
        } catch (SQLException ex) {
            throw new IllegalStateException("执行测试表结构脚本 db/test-schema.sql 失败", ex);
        }
    }
}
