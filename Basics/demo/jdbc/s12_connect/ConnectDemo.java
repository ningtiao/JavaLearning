import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.ZoneId;

/**
 * 第一个 JDBC 程序。对应文档第 12.4 节。
 *
 * <p>演示：
 *   - 不需要 Class.forName（JDBC 4.0 的 SPI 自动注册，见文档第 11 节）
 *   - 建一条连接到底要多久（为第 19 节的连接池做对比）
 *   - 用 DatabaseMetaData 看服务端和驱动的版本
 *   - 把 JVM 时区和 MySQL 时区一起打出来（排查 8 小时偏差，见第 21 节坑 1）
 */
public class ConnectDemo {

    public static void main(String[] args) {
        System.out.println("=== 1. 建立连接 ===");
        long t0 = System.nanoTime();

        try (Connection conn = Db.open()) {
            long cost = (System.nanoTime() - t0) / 1_000_000;
            System.out.println("建连接耗时   : " + cost + " ms   ← 记住这个数，第 19 节要用");

            System.out.println();
            System.out.println("=== 2. 版本与状态 ===");
            DatabaseMetaData meta = conn.getMetaData();
            System.out.println("数据库       : " + meta.getDatabaseProductName()
                             + " " + meta.getDatabaseProductVersion());
            System.out.println("驱动         : " + meta.getDriverName()
                             + " " + meta.getDriverVersion());
            System.out.println("JDBC 版本    : " + meta.getJDBCMajorVersion()
                             + "." + meta.getJDBCMinorVersion());
            System.out.println("当前库       : " + conn.getCatalog());
            System.out.println("自动提交     : " + conn.getAutoCommit()
                             + "   ← 默认 true，每条 SQL 自己是一个事务");
            System.out.println("隔离级别     : " + Db.isolationName(conn.getTransactionIsolation()));
            System.out.println("只读         : " + conn.isReadOnly());

            System.out.println();
            System.out.println("=== 3. 时区对照（偏 8 小时就看这里）===");
            System.out.println("JVM 时区     : " + ZoneId.systemDefault());
            System.out.println("Java now()   : " + LocalDateTime.now());
            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery(
                         "SELECT @@time_zone, @@system_time_zone, NOW(), "
                       + "@@character_set_server, @@transaction_isolation")) {
                if (rs.next()) {
                    System.out.println("MySQL 时区   : " + rs.getString(1));
                    System.out.println("MySQL 系统时区: " + rs.getString(2));
                    System.out.println("MySQL NOW()  : " + rs.getString(3));
                    System.out.println("服务端字符集 : " + rs.getString(4)
                                     + "   ← 必须是 utf8mb4");
                    System.out.println("服务端隔离级别: " + rs.getString(5));
                }
            }

            System.out.println();
            System.out.println("=== 4. 连接是否可用 ===");
            System.out.println("conn.isValid(2) = " + conn.isValid(2)
                             + "   ← 连接池用这个做健康检查，不用 SELECT 1");

        } catch (SQLException e) {
            System.err.println("连接失败。errorCode=" + e.getErrorCode()
                             + " sqlState=" + e.getSQLState());
            System.err.println("message: " + e.getMessage());
            System.err.println();
            System.err.println("对照文档 12.4 节的三个高频报错：");
            System.err.println("  Communications link failure        → MySQL 没启动 / 端口不对");
            System.err.println("  Public Key Retrieval is not allowed → URL 加 allowPublicKeyRetrieval=true");
            System.err.println("  Access denied                       → 密码错，或账号认证插件在 8.4 上已不加载");
            System.exit(1);
        }
    }
}
