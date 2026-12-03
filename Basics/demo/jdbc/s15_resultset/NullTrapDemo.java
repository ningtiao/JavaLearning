import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * getInt 把 NULL 读成 0 —— JDBC 最隐蔽的陷阱。对应文档第 15.4 节。
 *
 * <p>测试数据里 carol（id=3）的 age 是 NULL，正好用来演示。
 */
public class NullTrapDemo {

    public static void main(String[] args) throws Exception {
        try (Connection conn = Db.open()) {

            System.out.println("=== 1. 同一个 NULL 列，不同取法的结果 ===");
            System.out.println();

            String sql = "SELECT id, username, age, nickname, balance, status "
                       + "FROM users WHERE username = ?";
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, "carol");
                try (ResultSet rs = ps.executeQuery()) {
                    if (!rs.next()) {
                        System.out.println("没有 carol，请先执行 sql/seed.sql");
                        return;
                    }

                    System.out.println("carol 的 age 在数据库里是 NULL：");
                    System.out.println();

                    int ageAsInt = rs.getInt("age");
                    boolean wasNull = rs.wasNull();        // 必须紧跟在取值之后

                    System.out.printf("  %-38s = %s%n",
                            "rs.getInt(\"age\")", ageAsInt + "        ← 看不出是 NULL");
                    System.out.printf("  %-38s = %s%n",
                            "rs.wasNull()（紧跟其后）", wasNull + "     ← 要靠这个判断");
                    System.out.printf("  %-38s = %s%n",
                            "rs.getObject(\"age\", Integer.class)",
                            rs.getObject("age", Integer.class) + "     ← 一步到位，推荐");
                    System.out.printf("  %-38s = %s%n",
                            "rs.getString(\"age\")", rs.getString("age"));
                    System.out.printf("  %-38s = %s%n",
                            "rs.getLong(\"age\")", rs.getLong("age"));
                    System.out.printf("  %-38s = %s%n",
                            "rs.getDouble(\"age\")", rs.getDouble("age"));
                    System.out.printf("  %-38s = %s%n",
                            "rs.getBoolean(\"age\")", rs.getBoolean("age"));
                    System.out.println();
                    System.out.printf("  %-38s = %s%n",
                            "rs.getBigDecimal(\"balance\")",
                            rs.getBigDecimal("balance") + "     ← 这是真的 0，不是 NULL");
                    System.out.printf("  %-38s = %s%n",
                            "rs.getBoolean(\"status\")",
                            rs.getBoolean("status") + "     （status=1 → true）");
                }
            }

            System.out.println();
            System.out.println("=== 2. wasNull() 的顺序敏感性 ===");
            System.out.println();
            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                ps.setString(1, "carol");
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();

                    rs.getInt("age");                    // NULL
                    String city = rs.getString("nickname");  // 非 NULL
                    System.out.println("取了 age(NULL) 再取 nickname(非NULL) 之后：");
                    System.out.println("  rs.wasNull() = " + rs.wasNull()
                                     + "   ← 判断的是 nickname，不是 age！");
                    System.out.println("  （nickname 的值是 " + city + "）");
                    System.out.println();
                    System.out.println("结论：wasNull() 只对「上一次 getXxx」负责，顺序不能错。");
                }
            }

            System.out.println();
            System.out.println("=== 3. 聚合函数遇到 NULL ===");
            System.out.println();
            Db.query(conn, """
                    SELECT COUNT(*)              AS 总人数,
                           COUNT(age)            AS 填了年龄的人数,
                           AVG(age)              AS 平均年龄_忽略NULL,
                           SUM(age)/COUNT(*)     AS 平均年龄_NULL当没有,
                           AVG(IFNULL(age,0))    AS 平均年龄_NULL当0
                    FROM users""");

            System.out.println("=== 4. 互补条件加起来不等于总数 ===");
            System.out.println();
            Db.query(conn, """
                    SELECT (SELECT COUNT(*) FROM users)                 AS 总数,
                           (SELECT COUNT(*) FROM users WHERE age > 30)  AS 大于30,
                           (SELECT COUNT(*) FROM users WHERE age <= 30) AS 小于等于30,
                           (SELECT COUNT(*) FROM users WHERE age IS NULL) AS 未填写""");
            System.out.println("大于30 + 小于等于30 ≠ 总数，差的就是 age IS NULL 的那一行。");

            System.out.println();
            System.out.println("=== 5. NOT IN 碰上 NULL 返回空结果 ===");
            System.out.println();
            System.out.println("-- orders.user_id 本身没有 NULL，这里手动造一个 NULL 进子查询：");
            Db.query(conn, """
                    SELECT COUNT(*) AS 用NOT_IN查到的行数
                    FROM users
                    WHERE id NOT IN (SELECT user_id FROM orders UNION SELECT NULL)""");
            Db.query(conn, """
                    SELECT COUNT(*) AS 用NOT_EXISTS查到的行数
                    FROM users u
                    WHERE NOT EXISTS (SELECT 1 FROM orders o WHERE o.user_id = u.id)""");
            System.out.println("NOT IN 的子查询里只要有一个 NULL，整个条件永远不为真 → 查到 0 行。");
            System.out.println("NOT EXISTS 没有这个问题，所以优先用它。");
        }
    }
}
