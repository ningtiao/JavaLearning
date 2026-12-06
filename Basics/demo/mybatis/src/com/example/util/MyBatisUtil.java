package com.example.util;

import org.apache.ibatis.io.Resources;
import org.apache.ibatis.jdbc.ScriptRunner;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;

/**
 * 第 2 节：三个组件的生命周期
 * - SqlSessionFactoryBuilder：用完即弃
 * - SqlSessionFactory：应用级单例（这里用静态字段 + 静态块）
 * - SqlSession：一次会话，非线程安全，必须 try-with-resources
 */
public final class MyBatisUtil {

    private static final SqlSessionFactory FACTORY;

    static {
        try (InputStream in = Resources.getResourceAsStream("mybatis-config.xml")) {
            FACTORY = new SqlSessionFactoryBuilder().build(in);
        } catch (Exception e) {
            throw new ExceptionInInitializerError(e);
        }
        initSchema();
    }

    private MyBatisUtil() { }

    public static SqlSessionFactory factory() {
        return FACTORY;
    }

    /** 每次运行重建表和测试数据，保证各 demo 互不干扰 */
    public static void initSchema() {
        try (SqlSession session = FACTORY.openSession()) {
            Connection conn = session.getConnection();
            ScriptRunner runner = new ScriptRunner(conn);
            runner.setLogWriter(null);      // 不打印脚本内容
            runner.setErrorLogWriter(null);
            try (Reader reader = new InputStreamReader(
                    Resources.getResourceAsStream("sql/schema.sql"), StandardCharsets.UTF_8)) {
                runner.runScript(reader);
            }
            session.commit();
        } catch (Exception e) {
            throw new IllegalStateException("初始化 schema 失败", e);
        }
    }

    public static void title(String s) {
        System.out.println();
        System.out.println("=== " + s + " ===");
    }
}
