import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * MySQL 类型到 Java 类型的映射。对应文档第 15.3 节。
 *
 * <p>两个重点：
 *   DATETIME ↔ LocalDateTime（都不带时区，中间没有换算，所以不会偏 8 小时）
 *   DECIMAL  ↔ BigDecimal（double 会丢精度）
 */
public class TypeMappingDemo {

    public static void main(String[] args) throws Exception {
        try (Connection conn = Db.open()) {

            System.out.println("=== 1. 时间类型：新旧 API 对比 ===");
            System.out.println();
            String sql = "SELECT id, username, balance, created_at FROM users WHERE id = ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setLong(1, 1L);
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("没有数据，请先执行 sql/seed.sql");
                        return;
                    }

                    // 推荐：JDBC 4.2 起直接支持 java.time
                    LocalDateTime createdAt = rs.getObject("created_at", LocalDateTime.class);
                    // 旧写法：java.sql.Timestamp，可变、线程不安全、时区行为隐晦
                    Timestamp ts = rs.getTimestamp("created_at");

                    System.out.println("getObject(col, LocalDateTime.class) = " + createdAt + "   ← 推荐");
                    System.out.println("getTimestamp(col)                   = " + ts + "   ← 旧 API");
                    System.out.println("getString(col)                      = " + rs.getString("created_at"));
                    System.out.println();
                    System.out.println("LocalDate 部分  : " + createdAt.toLocalDate());
                    System.out.println("LocalTime 部分  : " + createdAt.toLocalTime());

                    System.out.println();
                    System.out.println("=== 2. DECIMAL：BigDecimal vs double ===");
                    System.out.println();
                    BigDecimal exact = rs.getBigDecimal("balance");
                    double lossy = rs.getDouble("balance");
                    System.out.println("getBigDecimal(\"balance\") = " + exact + "   ← 精确");
                    System.out.println("getDouble(\"balance\")     = " + lossy + "   ← 可能丢精度");
                }
            }

            System.out.println();
            System.out.println("=== 3. BigDecimal 的三个使用要点 ===");
            System.out.println();
            BigDecimal a = new BigDecimal("1.0");
            BigDecimal b = new BigDecimal("1.00");
            System.out.println("① 比较用 compareTo 不用 equals");
            System.out.println("   new BigDecimal(\"1.0\").equals(new BigDecimal(\"1.00\"))    = "
                             + a.equals(b) + "   ← 标度不同就不相等");
            System.out.println("   new BigDecimal(\"1.0\").compareTo(new BigDecimal(\"1.00\")) = "
                             + a.compareTo(b) + "        ← 0 表示相等");
            System.out.println();
            System.out.println("② 构造要用字符串");
            System.out.println("   new BigDecimal(0.1)      = " + new BigDecimal(0.1));
            System.out.println("   new BigDecimal(\"0.1\")    = " + new BigDecimal("0.1"));
            System.out.println("   BigDecimal.valueOf(0.1)  = " + BigDecimal.valueOf(0.1));
            System.out.println();
            System.out.println("③ 除法必须给精度和舍入方式");
            BigDecimal x = new BigDecimal("10");
            BigDecimal y = new BigDecimal("3");
            try {
                System.out.println("   x.divide(y) = " + x.divide(y));
            } catch (ArithmeticException e) {
                System.out.println("   x.divide(y) → ArithmeticException: " + e.getMessage());
            }
            System.out.println("   x.divide(y, 2, RoundingMode.HALF_UP) = "
                             + x.divide(y, 2, RoundingMode.HALF_UP));

            System.out.println();
            System.out.println("=== 4. 写入：setObject 直接认 java.time ===");
            System.out.println();
            System.out.println("ps.setObject(i, LocalDateTime.now())  → DATETIME");
            System.out.println("ps.setObject(i, LocalDate.of(2026,1,1)) → DATE");
            System.out.println("ps.setBigDecimal(i, new BigDecimal(\"199.00\")) → DECIMAL");
            System.out.println("ps.setNull(i, Types.INTEGER)          → NULL");
            System.out.println();
            System.out.println("演示值: " + LocalDateTime.now() + " / " + LocalDate.now());

            System.out.println();
            System.out.println("=== 5. ResultSetMetaData：处理不确定的列 ===");
            System.out.println();
            // getColumnLabel 返回别名，getColumnName 返回原始列名
            Db.query(conn, """
                    SELECT city            AS 城市,
                           COUNT(*)        AS 人数,
                           AVG(age)        AS 平均年龄,
                           SUM(balance)    AS 总余额
                    FROM users GROUP BY city ORDER BY 人数 DESC, 城市""");
        }
    }
}
