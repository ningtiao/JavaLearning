import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * 事务：转账。对应文档第 17.2 节。
 *
 * <p>三个场景：
 *   ① 正常转账 → 提交
 *   ② 余额不足 → 扣款那一步就没成功
 *   ③ 收款账户不存在 → 扣款已经成功了，但整体回滚，钱不会凭空消失
 *
 * <p>第 ③ 个场景是事务的全部价值所在。
 *
 * <p>程序结尾会把余额改回初始值，可以反复运行。
 */
public class TransferDemo {

    private static final long ALICE = 1L;
    private static final long BOB = 2L;

    public static void main(String[] args) throws Exception {
        BigDecimal aliceBefore;
        BigDecimal bobBefore;

        try (Connection conn = Db.open()) {
            aliceBefore = Db.balanceOf(conn, ALICE);
            bobBefore = Db.balanceOf(conn, BOB);
            if (aliceBefore == null || bobBefore == null) {
                System.out.println("没有测试数据，请先执行 sql/seed.sql");
                return;
            }
        }

        System.out.println("=== 转账前 ===");
        printBalances();

        System.out.println();
        System.out.println("=== 场景 1：转账 200 元 alice → bob（应该成功）===");
        run(ALICE, BOB, new BigDecimal("200.00"));
        printBalances();

        System.out.println();
        System.out.println("=== 场景 2：转账 99999 元（余额不足，应该回滚）===");
        run(ALICE, BOB, new BigDecimal("99999.00"));
        printBalances();

        System.out.println();
        System.out.println("=== 场景 3：转给不存在的账户 999 ===");
        System.out.println("（注意：扣款那一步是成功的，但整体回滚了）");
        run(ALICE, 999L, new BigDecimal("100.00"));
        printBalances();

        System.out.println();
        System.out.println("=== 还原初始余额，方便反复运行 ===");
        restore(ALICE, aliceBefore);
        restore(BOB, bobBefore);
        printBalances();
    }

    /**
     * 从 fromId 转 amount 给 toId。
     * 余额不足或任何一步失败都整体回滚。
     */
    public static void transfer(Connection conn, long fromId, long toId, BigDecimal amount)
            throws SQLException {

        String deduct = "UPDATE users SET balance = balance - ? WHERE id = ? AND balance >= ?";
        String add    = "UPDATE users SET balance = balance + ? WHERE id = ?";

        boolean originalAutoCommit = conn.getAutoCommit();
        try {
            conn.setAutoCommit(false);          // ① 开启事务

            // 扣款：把余额判断写进 WHERE，用影响行数判断成功与否（文档 6.4）
            try (PreparedStatement ps = conn.prepareStatement(deduct)) {
                ps.setBigDecimal(1, amount);
                ps.setLong(2, fromId);
                ps.setBigDecimal(3, amount);
                if (ps.executeUpdate() == 0) {
                    throw new IllegalStateException("余额不足或账户不存在: id=" + fromId);
                }
            }
            System.out.println("  扣款成功（此刻事务还没提交）");

            // 加款
            try (PreparedStatement ps = conn.prepareStatement(add)) {
                ps.setBigDecimal(1, amount);
                ps.setLong(2, toId);
                if (ps.executeUpdate() == 0) {
                    throw new IllegalStateException("收款账户不存在: id=" + toId);
                }
            }
            System.out.println("  加款成功");

            conn.commit();                      // ② 全部成功 → 提交
            System.out.println("  提交成功");

        } catch (Exception e) {
            conn.rollback();                    // ③ 任何失败 → 回滚
            System.out.println("  已回滚");
            throw (e instanceof SQLException se) ? se : new SQLException(e);
        } finally {
            // ④ 还原 autoCommit。用连接池时这一步特别重要：
            //    close() 只是归还连接，autoCommit=false 会留在连接上影响下一个使用者
            conn.setAutoCommit(originalAutoCommit);
        }
    }

    // ------------------------------------------------------------------

    private static void run(long from, long to, BigDecimal amount) {
        try (Connection conn = Db.open()) {
            transfer(conn, from, to, amount);
        } catch (SQLException e) {
            Throwable cause = e.getCause() != null ? e.getCause() : e;
            System.out.println("  捕获异常: " + cause.getMessage());
        }
    }

    private static void printBalances() {
        try (Connection conn = Db.open()) {
            System.out.printf("  alice(id=1) = %-10s bob(id=2) = %s%n",
                    Db.balanceOf(conn, ALICE), Db.balanceOf(conn, BOB));
        } catch (SQLException e) {
            System.err.println("查询余额失败: " + e.getMessage());
        }
    }

    private static void restore(long id, BigDecimal balance) throws SQLException {
        try (Connection conn = Db.open();
             PreparedStatement ps =
                     conn.prepareStatement("UPDATE users SET balance = ? WHERE id = ?")) {
            ps.setBigDecimal(1, balance);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }
}
