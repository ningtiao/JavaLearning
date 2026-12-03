import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 迷你 JdbcTemplate。对应文档第 20.3 节。
 *
 * <p>消掉裸 JDBC 的两类重复：资源管理 + 行映射。
 *
 * <p>每个方法都有两个版本：
 *   不带 Connection —— 自己管连接，适合单条语句
 *   带 Connection   —— 参与调用方的事务（事务的边界是 Connection，见文档 17.5 ③）
 */
public final class DbUtil {

    private static DataSource ds() {
        return DataSourceProvider.get();
    }

    // ================= 查 =================

    public static <T> List<T> queryList(String sql, RowMapper<T> mapper, Object... params) {
        try (Connection conn = ds().getConnection()) {
            return queryList(conn, sql, mapper, params);
        } catch (SQLException e) {
            throw new DataAccessException("查询失败: " + sql, e);
        }
    }

    public static <T> List<T> queryList(Connection conn, String sql,
                                        RowMapper<T> mapper, Object... params) {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapper.map(rs));
                }
                return list;
            }
        } catch (SQLException e) {
            throw new DataAccessException("查询失败: " + sql, e);
        }
    }

    /** 查单行。查不到返回 Optional.empty()（这是正常业务分支），查到多行抛异常。 */
    public static <T> Optional<T> queryOne(String sql, RowMapper<T> mapper, Object... params) {
        List<T> list = queryList(sql, mapper, params);
        if (list.size() > 1) {
            throw new DataAccessException(
                    "期望最多 1 行，实际 " + list.size() + " 行: " + sql, null);
        }
        return list.isEmpty() ? Optional.empty() : Optional.ofNullable(list.get(0));
    }

    public static <T> Optional<T> queryOne(Connection conn, String sql,
                                           RowMapper<T> mapper, Object... params) {
        List<T> list = queryList(conn, sql, mapper, params);
        if (list.size() > 1) {
            throw new DataAccessException(
                    "期望最多 1 行，实际 " + list.size() + " 行: " + sql, null);
        }
        return list.isEmpty() ? Optional.empty() : Optional.ofNullable(list.get(0));
    }

    /** 查单个值：COUNT / SUM / MAX 这类。 */
    public static <T> T queryScalar(String sql, Class<T> type, Object... params) {
        List<T> list = queryList(sql, rs -> rs.getObject(1, type), params);
        if (list.isEmpty()) {
            throw new DataAccessException("聚合查询没有返回行: " + sql, null);
        }
        return list.get(0);
    }

    // ================= 增删改 =================

    public static int update(String sql, Object... params) {
        try (Connection conn = ds().getConnection()) {
            return update(conn, sql, params);
        } catch (SQLException e) {
            throw new DataAccessException("执行失败: " + sql, e);
        }
    }

    public static int update(Connection conn, String sql, Object... params) {
        requireWhereForDangerousStatements(sql);
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException("执行失败: " + sql, e);
        }
    }

    /** INSERT 并返回自增主键。 */
    public static long insertReturningKey(String sql, Object... params) {
        try (Connection conn = ds().getConnection()) {
            return insertReturningKey(conn, sql, params);
        } catch (SQLException e) {
            throw new DataAccessException("插入失败: " + sql, e);
        }
    }

    public static long insertReturningKey(Connection conn, String sql, Object... params) {
        try (PreparedStatement ps =
                     conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, params);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);       // 只能用下标，列名由驱动决定
                }
                throw new DataAccessException("没有返回自增主键: " + sql, null);
            }
        } catch (SQLException e) {
            throw new DataAccessException("插入失败: " + sql, e);
        }
    }

    /** 批量执行。URL 上要有 rewriteBatchedStatements=true 才有加速（文档 18.1）。 */
    public static int[] batch(Connection conn, String sql, List<Object[]> rows, int batchSize) {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            List<Integer> counts = new ArrayList<>();
            for (int i = 0; i < rows.size(); i++) {
                bind(ps, rows.get(i));
                ps.addBatch();
                if (i % batchSize == batchSize - 1) {
                    for (int c : ps.executeBatch()) {
                        counts.add(c);
                    }
                    ps.clearBatch();
                }
            }
            for (int c : ps.executeBatch()) {     // 收尾那一批，漏了就丢数据
                counts.add(c);
            }
            return counts.stream().mapToInt(Integer::intValue).toArray();
        } catch (SQLException e) {
            throw new DataAccessException("批量执行失败: " + sql, e);
        }
    }

    // ================= 事务 =================

    /**
     * 事务模板。业务代码只写 lambda，
     * commit / rollback / 还原 autoCommit 这套模板由这里统一负责，不可能写漏。
     */
    public static <T> T inTransaction(TxCallback<T> work) {
        Connection conn = null;
        boolean original = true;
        try {
            conn = ds().getConnection();
            original = conn.getAutoCommit();
            conn.setAutoCommit(false);

            T result = work.doInTransaction(conn);

            conn.commit();
            return result;

        } catch (Exception e) {
            if (conn != null) {
                try {
                    conn.rollback();
                } catch (SQLException re) {
                    e.addSuppressed(re);
                }
            }
            throw (e instanceof DataAccessException dae)
                    ? dae : new DataAccessException("事务执行失败", e);
        } finally {
            if (conn != null) {
                try {
                    // 用连接池时 close() 只是归还，autoCommit=false 会留在连接上，必须还原
                    conn.setAutoCommit(original);
                    conn.close();
                } catch (SQLException ignore) {
                    // 归还失败只能记日志，这里不往外抛以免盖掉业务异常
                }
            }
        }
    }

    /**
     * 带死锁重试的事务。对应文档第 21 节坑 5。
     *
     * <p>只重试 SQLState = 40001（死锁 1213 / 锁等待超时 1205），
     * 其他异常重试没意义还会放大问题。退避带随机抖动，避免两个事务同步重试又撞一次。
     */
    public static <T> T inTransactionWithRetry(int maxAttempts, TxCallback<T> work) {
        for (int attempt = 1; ; attempt++) {
            try {
                return inTransaction(work);
            } catch (DataAccessException e) {
                if (attempt >= maxAttempts || !isRetryable(e)) {
                    throw e;
                }
                long sleep = (1L << (attempt - 1)) * 50
                           + ThreadLocalRandom.current().nextInt(50);
                System.out.println("  检测到并发冲突，第 " + attempt + " 次重试前等待 "
                                 + sleep + " ms");
                try {
                    Thread.sleep(sleep);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    throw e;
                }
            }
        }
    }

    public static boolean isRetryable(Throwable t) {
        while (t != null) {
            if (t instanceof SQLException se && "40001".equals(se.getSQLState())) {
                return true;
            }
            t = t.getCause();
        }
        return false;
    }

    @FunctionalInterface
    public interface TxCallback<T> {
        T doInTransaction(Connection conn) throws Exception;
    }

    // ================= 内部 =================

    /** 统一绑定参数。注意下标从 1 开始（文档 13.5 ①）。 */
    private static void bind(PreparedStatement ps, Object... params) throws SQLException {
        if (params == null) {
            return;
        }
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);
        }
    }

    /** 粗粒度防护：不带 WHERE 的 UPDATE / DELETE 直接拒绝执行。 */
    private static void requireWhereForDangerousStatements(String sql) {
        String s = sql.trim().toLowerCase().replaceAll("\\s+", " ");
        boolean dangerous = s.startsWith("update ") || s.startsWith("delete ");
        if (dangerous && !s.contains(" where ")) {
            throw new DataAccessException("拒绝执行不带 WHERE 的全表操作: " + sql, null);
        }
    }

    private DbUtil() {}
}
