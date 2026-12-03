import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * 连接池 vs 每次新建连接。对应文档第 19.1 节。
 *
 * <p>各执行 N 次同样的简单查询，唯一区别是连接从哪来。
 * 查询本身只要 1～2 ms，建连接要上百毫秒 —— 差距全在这里。
 */
public class PoolVsNewPerf {

    private static final int TIMES = 200;
    private static final String SQL = "SELECT username FROM users WHERE id = ?";

    public static void main(String[] args) throws Exception {

        System.out.println("=== 预热（第一次建连接包含驱动加载，不计入统计）===");
        try (Connection c = Db.open()) {
            System.out.println("驱动已加载，连接可用: " + c.isValid(2));
        }
        DataSource ds = DataSourceProvider.get();
        try (Connection c = ds.getConnection()) {
            System.out.println("连接池已初始化，连接可用: " + c.isValid(2));
        }
        System.out.println();

        System.out.println("=== 各执行 " + TIMES + " 次 \"" + SQL + "\" ===");
        System.out.println();

        long poolMs = measurePool(ds);
        long newMs = measureNewConnection();

        System.out.println();
        System.out.println("=== 结果 ===");
        System.out.printf("%-42s %8d ms   (平均 %.1f ms/次)%n",
                "每次 DriverManager.getConnection()", newMs, newMs / (double) TIMES);
        System.out.printf("%-42s %8d ms   (平均 %.1f ms/次)%n",
                "从 HikariCP 池里 getConnection()", poolMs, poolMs / (double) TIMES);
        System.out.printf("%48s 快约 %d 倍%n", "→", newMs / Math.max(poolMs, 1));

        System.out.println();
        System.out.println("建一条连接的时间花在：TCP 握手 + MySQL 认证握手（caching_sha2_password");
        System.out.println("首次要做 RSA 公钥交换）+ 设置会话变量。而查询本身只要 1～2 ms。");
        System.out.println();
        System.out.println("连接池做的事很简单：启动时建好 N 条连接放着，用完归还而不是关闭。");
        System.out.println("conn.close() 在连接池下的语义是「归还」——照样要写，但它很快。");

        System.out.println();
        System.out.println("=== 池子状态 ===");
        DataSourceProvider.printPoolState("跑完之后");
    }

    private static long measurePool(DataSource ds) throws SQLException {
        System.out.print("连接池   ... ");
        long t0 = System.nanoTime();
        for (int i = 0; i < TIMES; i++) {
            try (Connection conn = ds.getConnection();              // 从池里取
                 PreparedStatement ps = conn.prepareStatement(SQL)) {
                ps.setLong(1, 1L);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        rs.getString(1);
                    }
                }
            }                                                        // close = 归还
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println(ms + " ms");
        return ms;
    }

    private static long measureNewConnection() throws SQLException {
        System.out.print("每次新建 ... ");
        long t0 = System.nanoTime();
        for (int i = 0; i < TIMES; i++) {
            try (Connection conn = Db.open();                        // 真的建一条新连接
                 PreparedStatement ps = conn.prepareStatement(SQL)) {
                ps.setLong(1, 1L);
                try (ResultSet rs = ps.executeQuery()) {
                    if (rs.next()) {
                        rs.getString(1);
                    }
                }
            }                                                        // close = 真的断开
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println(ms + " ms");
        return ms;
    }
}
