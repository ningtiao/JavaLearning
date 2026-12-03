import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.sql.SQLException;

/**
 * 几个示例共用的小工具。
 *
 * <p>注意这里用的是 DriverManager —— 只适合 demo。生产环境一律走连接池，
 * 原因见文档第 19 节（建一条连接要上百毫秒，是查询本身的几十倍）。
 */
public final class Db {

    /** 开一条新连接。调用方负责 close（用 try-with-resources）。 */
    public static Connection open() throws SQLException {
        return DriverManager.getConnection(
                DbConfig.url(), DbConfig.username(), DbConfig.password());
    }

    /** 把 Connection 的隔离级别常量翻译成可读名字。 */
    public static String isolationName(int level) {
        return switch (level) {
            case Connection.TRANSACTION_NONE             -> "NONE";
            case Connection.TRANSACTION_READ_UNCOMMITTED -> "READ_UNCOMMITTED";
            case Connection.TRANSACTION_READ_COMMITTED   -> "READ_COMMITTED";
            case Connection.TRANSACTION_REPEATABLE_READ  -> "REPEATABLE_READ";
            case Connection.TRANSACTION_SERIALIZABLE     -> "SERIALIZABLE";
            default -> "UNKNOWN(" + level + ")";
        };
    }

    /** 查一个用户的余额，查不到返回 null。 */
    public static BigDecimal balanceOf(Connection conn, long id) throws SQLException {
        try (PreparedStatement ps =
                     conn.prepareStatement("SELECT balance FROM users WHERE id = ?")) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getBigDecimal("balance") : null;
            }
        }
    }

    /**
     * 用 ResultSetMetaData 把任意结果集打成表格。对应文档第 15.5 节。
     * 用 getColumnLabel 而不是 getColumnName，这样 AS 别名才能正确显示。
     */
    public static void printResultSet(ResultSet rs) throws SQLException {
        ResultSetMetaData meta = rs.getMetaData();
        int cols = meta.getColumnCount();

        StringBuilder header = new StringBuilder();
        for (int i = 1; i <= cols; i++) {
            header.append(String.format("%-22s", meta.getColumnLabel(i)));
        }
        System.out.println(header);
        System.out.println("-".repeat(22 * cols));

        int rows = 0;
        while (rs.next()) {
            StringBuilder line = new StringBuilder();
            for (int i = 1; i <= cols; i++) {
                Object v = rs.getObject(i);
                line.append(String.format("%-22s", v == null ? "NULL" : v));
            }
            System.out.println(line);
            rows++;
        }
        System.out.println("(" + rows + " 行)");
    }

    /** 直接执行一条查询并打印结果，省掉重复的 try-with-resources。 */
    public static void query(Connection conn, String sql, Object... params) throws SQLException {
        System.out.println("SQL> " + sql);
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            try (ResultSet rs = ps.executeQuery()) {
                printResultSet(rs);
            }
        }
        System.out.println();
    }

    private Db() {}
}
