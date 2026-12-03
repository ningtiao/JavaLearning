import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 资源管理。对应文档第 16 节。
 *
 * <p>这个程序不会真的去泄漏 151 条连接把数据库打挂（那是在搞破坏），
 * 而是：
 *   ① 演示 try-with-resources 的关闭顺序和被抑制异常
 *   ② 用一个可见的方式说明「循环里不关 Statement」会累积多少资源
 *   ③ 查一下数据库当前的连接数，告诉你泄漏时该看哪个指标
 */
public class ResourceDemo {

    public static void main(String[] args) throws Exception {

        System.out.println("=== 1. try-with-resources 的关闭顺序 ===");
        System.out.println();
        demoCloseOrder();

        System.out.println();
        System.out.println("=== 2. close() 异常不会吞掉业务异常 ===");
        System.out.println();
        demoSuppressed();

        System.out.println();
        System.out.println("=== 3. 三层嵌套的标准写法 ===");
        System.out.println();
        demoRealQuery();

        System.out.println();
        System.out.println("=== 4. 循环里复用 PreparedStatement ===");
        System.out.println();
        demoReusePreparedStatement();

        System.out.println();
        System.out.println("=== 5. 泄漏时该看的指标 ===");
        System.out.println();
        demoConnectionStats();
    }

    /** 一个假的资源，用来把关闭顺序打出来 */
    record FakeResource(String name) implements AutoCloseable {
        @Override public void close() {
            System.out.println("  close: " + name);
        }
    }

    private static void demoCloseOrder() {
        System.out.println("声明顺序: conn → ps → rs");
        try (FakeResource conn = new FakeResource("conn");
             FakeResource ps = new FakeResource("ps");
             FakeResource rs = new FakeResource("rs")) {
            System.out.println("  （业务代码在这里执行）");
        }
        System.out.println("关闭顺序是声明顺序的反序 —— 先关子资源再关父资源，正是需要的顺序。");
    }

    record FailingResource(String name) implements AutoCloseable {
        @Override public void close() {
            throw new IllegalStateException("关闭 " + name + " 时出错");
        }
    }

    private static void demoSuppressed() {
        try {
            try (FailingResource r = new FailingResource("conn")) {
                throw new IllegalArgumentException("业务异常：这才是我真正想看到的");
            }
        } catch (Exception e) {
            System.out.println("主异常     : " + e);
            for (Throwable s : e.getSuppressed()) {
                System.out.println("被抑制异常 : " + s);
            }
            System.out.println();
            System.out.println("手写 finally { conn.close(); } 的话，close 的异常会盖掉业务异常，");
            System.out.println("排查时就只能看到「关闭失败」，根本不知道业务上出了什么事。");
        }
    }

    private static void demoRealQuery() throws SQLException {
        String sql = "SELECT id, username FROM users WHERE city = ? ORDER BY id";

        // conn 和 ps 一层，rs 单独一层 —— 因为 executeQuery() 必须在 setString() 之后
        try (Connection conn = Db.open();
             PreparedStatement ps = conn.prepareStatement(sql)) {

            ps.setString(1, "北京");

            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    System.out.println("  " + rs.getLong("id") + " " + rs.getString("username"));
                }
            }
        }
        System.out.println("3 行资源声明，替代了 13 行的 finally 版本。");
    }

    private static void demoReusePreparedStatement() throws SQLException {
        int n = 1000;

        // ✗ 反面写法（这里只说明，不执行）：
        //    for (int i = 0; i < n; i++) {
        //        PreparedStatement ps = conn.prepareStatement("SELECT ?");   // n 个没关的 ps
        //        ...
        //    }
        //    哪怕最后 conn 关了，这一次调用里就已经攒了 n 个未关闭的 Statement。

        // ✓ 正确写法：同一条 SQL 模板 prepare 一次，反复 setXxx + 执行
        long t0 = System.nanoTime();
        try (Connection conn = Db.open();
             PreparedStatement ps = conn.prepareStatement("SELECT ? AS n")) {
            long sum = 0;
            for (int i = 1; i <= n; i++) {
                ps.setInt(1, i);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        sum += rs.getLong("n");
                    }
                }
            }
            System.out.println("复用同一个 PreparedStatement 执行 " + n + " 次，和 = " + sum);
        }
        System.out.println("耗时 " + (System.nanoTime() - t0) / 1_000_000 + " ms");
        System.out.println("全程只有 1 个 Statement 对象，而且只 prepare 了一次。");
    }

    private static void demoConnectionStats() throws SQLException {
        try (Connection conn = Db.open();
             Statement st = conn.createStatement()) {

            try (ResultSet rs = st.executeQuery(
                    "SHOW VARIABLES LIKE 'max_connections'")) {
                if (rs.next()) {
                    System.out.println("max_connections    = " + rs.getString(2)
                                     + "   ← 泄漏这么多次，整个数据库就对所有应用拒绝服务");
                }
            }
            try (ResultSet rs = st.executeQuery(
                    "SHOW STATUS LIKE 'Threads_connected'")) {
                if (rs.next()) {
                    System.out.println("Threads_connected  = " + rs.getString(2)
                                     + "   ← 这个数持续增长就是泄漏");
                }
            }
            try (ResultSet rs = st.executeQuery(
                    "SHOW VARIABLES LIKE 'wait_timeout'")) {
                if (rs.next()) {
                    System.out.println("wait_timeout       = " + rs.getString(2)
                                     + " 秒   ← 连接池的 maxLifetime 必须比它小（第 19.4 节）");
                }
            }
            System.out.println();
            System.out.println("其他排查手段：");
            System.out.println("  SHOW PROCESSLIST;                              看每条连接在干什么");
            System.out.println("  config.setLeakDetectionThreshold(60_000);      HikariCP 打出借出连接的调用栈");
        }
    }
}
