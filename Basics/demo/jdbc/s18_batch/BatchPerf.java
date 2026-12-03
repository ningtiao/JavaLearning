import java.math.BigDecimal;
import java.sql.BatchUpdateException;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;

/**
 * 批量插入横评：四种常规写法 + 手拼多值 INSERT 作为对照。对应文档第 18 节。
 *
 * <p>核心结论：addBatch 本身不提速，必须配 URL 参数 rewriteBatchedStatements=true，
 * 驱动才会把 N 条 INSERT 改写成一条多值 INSERT，把 N 次网络往返压成 1 次。
 *
 * <p>耗时受机器、磁盘、网络影响，每次运行都不同，只看量级对比。
 *
 * <p>所有测试数据的 order_no 都带 BATCH_ 前缀，跑完自动删除。
 */
public class BatchPerf {

    private static final int ROWS = 10_000;
    private static final int BATCH_SIZE = 500;
    private static final String SQL =
            "INSERT INTO orders (order_no, user_id, amount, status) VALUES (?, ?, ?, 'CREATED')";

    public static void main(String[] args) throws Exception {
        System.out.println("每种写法插入 " + ROWS + " 行，分批大小 " + BATCH_SIZE);
        System.out.println("耗时只用于比较量级，绝对值每次运行都不同。");
        System.out.println();

        // 跑之前确认 URL 上到底有没有开改写参数
        boolean rewriteOn = DbConfig.url().contains("rewriteBatchedStatements=true");
        System.out.println("当前 db.properties 的 URL 是否开了 rewriteBatchedStatements=true : " + rewriteOn);
        System.out.println();

        cleanup();

        long t1 = measure("① 逐条 executeUpdate + autoCommit", BatchPerf::oneByOneAutoCommit);
        long t2 = measure("② 逐条 executeUpdate + 单事务", BatchPerf::oneByOneSingleTx);
        long t3 = measure("③ addBatch（URL 关掉改写）", c -> addBatch(c, BATCH_SIZE));
        long t4 = measure("④ addBatch（URL 开启改写）", c -> addBatch(c, BATCH_SIZE));
        long t5 = measure("⑤ 手拼多值 INSERT", c -> multiValues(c, BATCH_SIZE));

        System.out.println();
        System.out.println("=== 汇总 ===");
        System.out.printf("%-42s %10s %8s%n", "写法", "耗时", "倍数");
        System.out.println("-".repeat(62));
        report("① 逐条 executeUpdate + autoCommit", t1, t1);
        report("② 逐条 executeUpdate + 单事务", t2, t1);
        report("③ addBatch（看 URL 实际配置）", t3, t1);
        report("④ addBatch（同上，再跑一次）", t4, t1);
        report("⑤ 手拼多值 INSERT", t5, t1);

        System.out.println();
        System.out.println("③ ④ 用的是同一份代码 —— 它们快不快完全取决于 URL 上的");
        System.out.println("rewriteBatchedStatements。想看差别，把 db.properties 里这个参数");
        System.out.println("改成 false 再跑一次，对比 ③ 和 ⑤ 的耗时。");
        System.out.println();
        System.out.println("④ 和 ⑤ 速度接近，但 ④ 是标准 JDBC API、能防注入、代码干净。");
        System.out.println("所以不要自己拼多值 SQL。");

        System.out.println();
        demoBatchFailure();

        cleanup();
        System.out.println();
        System.out.println("已清理所有 BATCH_ 测试数据");
    }

    // ---------------- ① 逐条 + 自动提交 ----------------
    private static void oneByOneAutoCommit(Connection conn) throws SQLException {
        conn.setAutoCommit(true);
        try (PreparedStatement ps = conn.prepareStatement(SQL)) {
            for (int i = 0; i < ROWS; i++) {
                bind(ps, i);
                ps.executeUpdate();          // ROWS 次网络往返 + ROWS 次事务提交
            }
        }
    }

    // ---------------- ② 逐条 + 单事务 ----------------
    private static void oneByOneSingleTx(Connection conn) throws SQLException {
        conn.setAutoCommit(false);
        try (PreparedStatement ps = conn.prepareStatement(SQL)) {
            for (int i = 0; i < ROWS; i++) {
                bind(ps, i);
                ps.executeUpdate();          // 还是 ROWS 次往返，但只提交 1 次
            }
        }
        conn.commit();
    }

    // ---------------- ③④ addBatch ----------------
    private static void addBatch(Connection conn, int batchSize) throws SQLException {
        conn.setAutoCommit(false);
        try (PreparedStatement ps = conn.prepareStatement(SQL)) {
            for (int i = 0; i < ROWS; i++) {
                bind(ps, i);
                ps.addBatch();
                if (i % batchSize == batchSize - 1) {
                    ps.executeBatch();
                    ps.clearBatch();
                }
            }
            ps.executeBatch();               // 收尾那一批，漏了就丢数据
        }
        conn.commit();
    }

    // ---------------- ⑤ 手拼多值 INSERT（不推荐，只为对比）----------------
    private static void multiValues(Connection conn, int batchSize) throws SQLException {
        conn.setAutoCommit(false);
        int done = 0;
        while (done < ROWS) {
            int n = Math.min(batchSize, ROWS - done);

            StringBuilder sb = new StringBuilder(
                    "INSERT INTO orders (order_no, user_id, amount, status) VALUES ");
            for (int i = 0; i < n; i++) {
                sb.append(i == 0 ? "" : ",").append("(?,?,?,'CREATED')");
            }

            try (PreparedStatement ps = conn.prepareStatement(sb.toString())) {
                for (int i = 0; i < n; i++) {
                    int p = i * 3;
                    ps.setString(p + 1, "BATCH_" + (done + i));
                    ps.setLong(p + 2, 1L);
                    ps.setBigDecimal(p + 3, new BigDecimal("9.90"));
                }
                ps.executeUpdate();
            }
            done += n;
        }
        conn.commit();
    }

    // ---------------- 批处理中途失败 ----------------
    private static void demoBatchFailure() throws SQLException {
        System.out.println("=== 批处理中途失败：唯一键冲突 ===");
        System.out.println();

        try (Connection conn = Db.open()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(SQL)) {
                ps.setString(1, "BATCH_FAIL_1");
                ps.setLong(2, 1L);
                ps.setBigDecimal(3, new BigDecimal("1.00"));
                ps.addBatch();

                // 故意重复，触发 uk_order_no 冲突
                ps.setString(1, "BATCH_FAIL_1");
                ps.setLong(2, 1L);
                ps.setBigDecimal(3, new BigDecimal("2.00"));
                ps.addBatch();

                ps.executeBatch();
                conn.commit();
                System.out.println("没有冲突？检查 uk_order_no 索引是否存在");

            } catch (BatchUpdateException e) {
                conn.rollback();
                System.out.println("BatchUpdateException:");
                System.out.println("  errorCode = " + e.getErrorCode()
                                 + "   sqlState = " + e.getSQLState() + "   （1062/23000 = 唯一键冲突）");
                int[] counts = e.getUpdateCounts();
                System.out.print("  各条语句的结果: ");
                for (int c : counts) {
                    System.out.print(switch (c) {
                        case Statement.SUCCESS_NO_INFO -> "[成功但不知行数] ";
                        case Statement.EXECUTE_FAILED  -> "[失败] ";
                        default -> "[" + c + " 行] ";
                    });
                }
                System.out.println();
                System.out.println("  已回滚 —— 批处理一定要配事务，否则已执行的部分可能留在库里");
                System.out.println();
                System.out.println("想要「失败的跳过、成功的保留」，用 INSERT IGNORE");
                System.out.println("或 ON DUPLICATE KEY UPDATE，不要靠 catch 异常。");
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    // ------------------------------------------------------------------

    @FunctionalInterface
    private interface BatchWork {
        void run(Connection conn) throws SQLException;
    }

    private static long measure(String name, BatchWork work) throws SQLException {
        cleanup();
        System.out.print("正在跑 " + name + " ... ");
        long t0 = System.nanoTime();
        try (Connection conn = Db.open()) {
            work.run(conn);
        }
        long ms = (System.nanoTime() - t0) / 1_000_000;
        System.out.println(ms + " ms");
        return ms;
    }

    private static void report(String name, long ms, long baseline) {
        System.out.printf("%-42s %8d ms %7s%n",
                name, ms, baseline > 0 ? (baseline / Math.max(ms, 1)) + "x" : "-");
    }

    private static void bind(PreparedStatement ps, int i) throws SQLException {
        ps.setString(1, "BATCH_" + i);
        ps.setLong(2, 1L);
        ps.setBigDecimal(3, new BigDecimal("9.90"));
    }

    private static void cleanup() throws SQLException {
        try (Connection conn = Db.open();
             PreparedStatement ps = conn.prepareStatement(
                     "DELETE FROM orders WHERE order_no LIKE 'BATCH_%'")) {
            ps.executeUpdate();
        }
    }
}
