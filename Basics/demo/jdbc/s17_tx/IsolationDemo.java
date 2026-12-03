import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * 用两条连接在 Java 里复现隔离级别的差异。对应文档第 17.4 节（以及 10.9 的命令行版本）。
 *
 * <p>两个实验：
 *   ① 不可重复读：READ_COMMITTED 下两次读不一样，REPEATABLE_READ 下一样
 *   ② 快照读 vs 当前读：RR 下 SELECT 看到旧值，但 UPDATE 基于最新值计算（丢失更新）
 *
 * <p>第 ② 个实验解释了为什么扣减必须写成
 *   UPDATE ... SET balance = balance - ? WHERE balance >= ?
 * 而不是「先 SELECT 查出来，再算好写回去」。
 */
public class IsolationDemo {

    private static final long TARGET = 1L;

    public static void main(String[] args) throws Exception {
        BigDecimal initial;
        try (Connection conn = Db.open()) {
            initial = Db.balanceOf(conn, TARGET);
            if (initial == null) {
                System.out.println("没有测试数据，请先执行 sql/seed.sql");
                return;
            }
        }
        System.out.println("初始余额: " + initial);
        System.out.println();

        System.out.println("##### 实验一：不可重复读 #####");
        System.out.println();
        System.out.printf("%-18s %-12s %-12s %s%n", "隔离级别", "第一次读", "第二次读", "结论");
        System.out.println("-".repeat(62));
        repeatableReadTest(Connection.TRANSACTION_READ_COMMITTED);
        repeatableReadTest(Connection.TRANSACTION_REPEATABLE_READ);

        System.out.println();
        System.out.println("##### 实验二：快照读 vs 当前读（RR 级别）#####");
        System.out.println();
        snapshotVsCurrentRead();

        restore(initial);
        System.out.println();
        System.out.println("已还原余额为 " + initial);
    }

    /**
     * A 读一次 → B 改并提交 → A 再读一次。
     * 两次读到的值是否相同，取决于 A 的隔离级别。
     */
    private static void repeatableReadTest(int level) throws SQLException {
        try (Connection a = Db.open(); Connection b = Db.open()) {
            a.setAutoCommit(false);
            // 必须在事务真正开始之前设置
            a.setTransactionIsolation(level);

            BigDecimal first = Db.balanceOf(a, TARGET);         // A 第一次读

            // B 是另一条连接 = 另一个独立事务
            b.setAutoCommit(false);
            setBalance(b, TARGET, first.add(new BigDecimal("500.00")));
            b.commit();                                          // B 已提交

            BigDecimal second = Db.balanceOf(a, TARGET);         // A 第二次读
            a.commit();

            boolean repeatable = first.compareTo(second) == 0;
            System.out.printf("%-18s %-12s %-12s %s%n",
                    Db.isolationName(level), first, second,
                    repeatable ? "可重复读 ✓" : "不可重复读 ✗");
        }
    }

    /**
     * RR 级别下：
     *   普通 SELECT 是「快照读」，看到事务开始时的一致性视图
     *   UPDATE     是「当前读」，基于最新已提交的值计算
     * 于是会出现「读到 1000，但 +1 之后变成 3001」这种反直觉的结果。
     */
    private static void snapshotVsCurrentRead() throws SQLException {
        try (Connection a = Db.open(); Connection b = Db.open()) {
            a.setAutoCommit(false);
            a.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);

            BigDecimal snapshot = Db.balanceOf(a, TARGET);
            System.out.println("A 开启事务并读到      : " + snapshot + "   （快照读）");

            b.setAutoCommit(false);
            BigDecimal newValue = snapshot.add(new BigDecimal("2000.00"));
            setBalance(b, TARGET, newValue);
            b.commit();
            System.out.println("B 把它改成并提交      : " + newValue);

            BigDecimal stillSnapshot = Db.balanceOf(a, TARGET);
            System.out.println("A 再读一次仍然是      : " + stillSnapshot + "   （快照没变 ✓）");

            // 当前读：基于最新值 newValue 而不是快照值
            try (PreparedStatement ps = a.prepareStatement(
                    "UPDATE users SET balance = balance + 1 WHERE id = ?")) {
                ps.setLong(1, TARGET);
                ps.executeUpdate();
            }
            BigDecimal afterUpdate = Db.balanceOf(a, TARGET);
            a.commit();

            System.out.println("A 执行 balance + 1 后 : " + afterUpdate + "   （当前读）");
            System.out.println();
            System.out.println("A 看到的是 " + snapshot + "，但 +1 的结果是 " + afterUpdate
                             + " 而不是 " + snapshot.add(BigDecimal.ONE) + "。");
            System.out.println("这就是「丢失更新」。所以扣减类操作必须把判断写进 WHERE：");
            System.out.println("  UPDATE users SET balance = balance - ? WHERE id = ? AND balance >= ?");
            System.out.println("想在读的时候就锁住，用当前读：");
            System.out.println("  SELECT balance FROM users WHERE id = ? FOR UPDATE");
        }
    }

    // ------------------------------------------------------------------

    private static void setBalance(Connection conn, long id, BigDecimal value) throws SQLException {
        try (PreparedStatement ps =
                     conn.prepareStatement("UPDATE users SET balance = ? WHERE id = ?")) {
            ps.setBigDecimal(1, value);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    private static void restore(BigDecimal value) throws SQLException {
        try (Connection conn = Db.open()) {
            setBalance(conn, TARGET, value);
        }
    }
}
