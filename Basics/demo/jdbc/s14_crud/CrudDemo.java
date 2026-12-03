import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 增删改查四件事。对应文档第 14 节。
 *
 * <p>重点演示两个容易错的返回值语义：
 *   - getGeneratedKeys() 必须配 Statement.RETURN_GENERATED_KEYS
 *   - executeUpdate() 返回的是「实际改变的行数」，值没变时返回 0
 *
 * <p>程序结尾会把自己插入的测试数据删掉，可以反复运行。
 */
public class CrudDemo {

    private static final String TEST_USER = "henry_crud_demo";

    public static void main(String[] args) throws Exception {
        try (Connection conn = Db.open()) {
            cleanup(conn);

            long id = insertAndGetKey(conn);
            updateDemo(conn, id);
            selectDemo(conn);
            deleteDemo(conn, id);
        }
    }

    // ---------------- 增：拿自增主键 ----------------
    private static long insertAndGetKey(Connection conn) throws SQLException {
        System.out.println("=== 1. INSERT 并拿自增主键 ===");

        String sql = "INSERT INTO users (username, password, nickname, age, balance, city) "
                   + "VALUES (?, ?, ?, ?, ?, ?)";

        // 关键：第二个参数告诉驱动「我要自增主键」。忘了它 getGeneratedKeys() 就是空的
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, TEST_USER);
            ps.setString(2, "hash_h");
            ps.setString(3, "亨利");
            ps.setInt(4, 29);
            ps.setBigDecimal(5, new BigDecimal("500.00"));
            ps.setString(6, "成都");

            int rows = ps.executeUpdate();

            long newId = -1;
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    newId = keys.getLong(1);        // 只能用下标 1，列名由驱动决定
                }
            }
            System.out.println("插入 " + rows + " 行，新 id = " + newId);
            System.out.println();
            return newId;
        }
    }

    // ---------------- 改：返回值的两种语义 ----------------
    private static void updateDemo(Connection conn, long id) throws SQLException {
        System.out.println("=== 2. UPDATE 与 executeUpdate() 的返回值 ===");

        String sql = "UPDATE users SET balance = ?, city = ? WHERE id = ?";

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, new BigDecimal("1500.00"));
            ps.setString(2, "广州");
            ps.setLong(3, id);
            System.out.println("改成 1500.00 / 广州 → 返回 " + ps.executeUpdate() + " 行");
        }

        // 再执行一次完全相同的更新：WHERE 命中了，但值没有变化
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBigDecimal(1, new BigDecimal("1500.00"));
            ps.setString(2, "广州");
            ps.setLong(3, id);
            int rows = ps.executeUpdate();
            System.out.println("改成同样的值     → 返回 " + rows + " 行"
                             + (rows == 0 ? "   ← 命中了但值没变，默认返回 Changed 不是 Matched" : ""));
        }

        // 状态流转模式：把判断写进 WHERE，用影响行数当返回值（文档 6.4）
        System.out.println();
        System.out.println("--- 用影响行数做状态流转判断 ---");
        String deduct = "UPDATE users SET balance = balance - ? WHERE id = ? AND balance >= ?";
        for (String amount : new String[]{"100.00", "999999.00"}) {
            try (PreparedStatement ps = conn.prepareStatement(deduct)) {
                ps.setBigDecimal(1, new BigDecimal(amount));
                ps.setLong(2, id);
                ps.setBigDecimal(3, new BigDecimal(amount));
                int rows = ps.executeUpdate();
                System.out.println("扣款 " + amount + " → " + rows + " 行"
                                 + (rows == 1 ? "   扣款成功" : "   余额不足，一分钱也没动"));
            }
        }
        System.out.println("当前余额: " + Db.balanceOf(conn, id));
        System.out.println();
    }

    // ---------------- 查 ----------------
    private static void selectDemo(Connection conn) throws SQLException {
        System.out.println("=== 3. SELECT ===");
        String sql = "SELECT id, username, nickname, age, balance, city, created_at "
                   + "FROM users WHERE city = ? AND status = ? ORDER BY id";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, "北京");
            ps.setInt(2, 1);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    System.out.printf("%d  %-10s %-8s %s%n",
                            rs.getLong("id"),
                            rs.getString("username"),
                            rs.getString("nickname"),
                            rs.getBigDecimal("balance"));
                }
            }
        }
        System.out.println();
    }

    // ---------------- 删 ----------------
    private static void deleteDemo(Connection conn, long id) throws SQLException {
        System.out.println("=== 4. DELETE ===");
        try (PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE id = ?")) {
            ps.setLong(1, id);
            System.out.println("删除测试数据 → " + ps.executeUpdate() + " 行");
        }
    }

    /** 清掉上次运行可能残留的测试数据，让程序可以反复执行 */
    private static void cleanup(Connection conn) throws SQLException {
        try (PreparedStatement ps =
                     conn.prepareStatement("DELETE FROM users WHERE username = ?")) {
            ps.setString(1, TEST_USER);
            ps.executeUpdate();
        }
    }
}
