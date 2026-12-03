import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Savepoint;

/**
 * Savepoint：部分回滚。对应文档第 17.3 节。
 *
 * <p>rollback(sp) 回到保存点、事务还活着；
 * rollback()     整个事务结束。
 *
 * <p>程序结尾清理自己插入的订单，可以反复运行。
 */
public class SavepointDemo {

    private static final String NO_A = "SP_DEMO_A";
    private static final String NO_B = "SP_DEMO_B";

    public static void main(String[] args) throws Exception {
        try (Connection conn = Db.open()) {
            cleanup(conn);

            System.out.println("=== 场景：A 必须成功，B 是可选步骤，失败不影响 A ===");
            System.out.println();

            boolean original = conn.getAutoCommit();
            try {
                conn.setAutoCommit(false);

                insertOrder(conn, NO_A, new BigDecimal("100.00"));
                System.out.println("插入 " + NO_A + " 成功");

                Savepoint sp = conn.setSavepoint("afterA");

                try {
                    insertOrder(conn, NO_B, new BigDecimal("200.00"));
                    System.out.println("插入 " + NO_B + " 成功");

                    sendNotification();         // 这里会抛异常

                } catch (Exception e) {
                    System.out.println("可选步骤失败: " + e.getMessage());
                    conn.rollback(sp);          // 只回到 sp，NO_A 还在
                    System.out.println("已回滚到保存点，主流程继续");
                }

                conn.commit();
                System.out.println("提交完成");

            } catch (Exception e) {
                conn.rollback();                // 不带参数 = 整个事务回滚
                System.out.println("整体回滚: " + e.getMessage());
                throw e;
            } finally {
                conn.setAutoCommit(original);
            }

            System.out.println();
            System.out.println("=== 结果：库里有哪些 demo 订单 ===");
            listDemoOrders(conn);

            System.out.println();
            System.out.println("=== 对比：同样的流程，但用 rollback() 整体回滚 ===");
            System.out.println();
            cleanup(conn);
            wholeRollback(conn);
            listDemoOrders(conn);

            cleanup(conn);
            System.out.println();
            System.out.println("已清理 demo 数据");
        }
    }

    private static void wholeRollback(Connection conn) throws SQLException {
        boolean original = conn.getAutoCommit();
        try {
            conn.setAutoCommit(false);
            insertOrder(conn, NO_A, new BigDecimal("100.00"));
            System.out.println("插入 " + NO_A + " 成功");
            insertOrder(conn, NO_B, new BigDecimal("200.00"));
            System.out.println("插入 " + NO_B + " 成功");
            sendNotification();
            conn.commit();
        } catch (Exception e) {
            conn.rollback();
            System.out.println("失败，整个事务回滚: " + e.getMessage());
        } finally {
            conn.setAutoCommit(original);
        }
    }

    // ------------------------------------------------------------------

    private static void insertOrder(Connection conn, String orderNo, BigDecimal amount)
            throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "INSERT INTO orders (order_no, user_id, amount, status) VALUES (?, ?, ?, 'CREATED')")) {
            ps.setString(1, orderNo);
            ps.setLong(2, 1L);
            ps.setBigDecimal(3, amount);
            ps.executeUpdate();
        }
    }

    /** 模拟一个会失败的外部调用 */
    private static void sendNotification() {
        throw new IllegalStateException("模拟的网络异常：通知服务不可用");
    }

    private static void listDemoOrders(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT order_no, amount FROM orders WHERE order_no LIKE 'SP_DEMO%' ORDER BY order_no");
             ResultSet rs = ps.executeQuery()) {
            boolean any = false;
            while (rs.next()) {
                System.out.println("  " + rs.getString("order_no") + "  " + rs.getBigDecimal("amount"));
                any = true;
            }
            if (!any) {
                System.out.println("  （没有任何 demo 订单）");
            }
        }
    }

    private static void cleanup(Connection conn) throws SQLException {
        try (PreparedStatement ps = conn.prepareStatement(
                "DELETE FROM orders WHERE order_no LIKE 'SP_DEMO%'")) {
            ps.executeUpdate();
        }
    }
}
