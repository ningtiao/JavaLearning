import java.math.BigDecimal;
import java.sql.Connection;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * 用户表的数据访问层。对应文档第 20.4 节。
 *
 * <p>对比文档 20.1 节那个 20 行的 findByCity，这里每个查询方法只有 1 行 ——
 * 资源管理、事务、异常包装全部收口在 DbUtil 里。
 */
public class UserDao {

    private static final String SELECT = "SELECT " + User.COLUMNS + " FROM users ";

    // ---------------- 查 ----------------

    public Optional<User> findById(long id) {
        return DbUtil.queryOne(SELECT + "WHERE id = ?", User.MAPPER, id);
    }

    public Optional<User> findByUsername(String username) {
        return DbUtil.queryOne(SELECT + "WHERE username = ?", User.MAPPER, username);
    }

    public List<User> findByCity(String city) {
        return DbUtil.queryList(SELECT + "WHERE city = ? ORDER BY id", User.MAPPER, city);
    }

    public List<User> findAll() {
        return DbUtil.queryList(SELECT + "ORDER BY id", User.MAPPER);
    }

    /** 分页。ORDER BY 带了唯一列 id 兜底，否则并列值会让同一行在两页都出现（文档 7.3）。 */
    public List<User> findPage(int page, int size) {
        return DbUtil.queryList(
                SELECT + "ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                User.MAPPER, size, (page - 1) * size);
    }

    public long count() {
        return DbUtil.queryScalar("SELECT COUNT(*) FROM users", Long.class);
    }

    public BigDecimal totalBalance() {
        return DbUtil.queryScalar("SELECT IFNULL(SUM(balance), 0) FROM users", BigDecimal.class);
    }

    /** IN 查询：按集合大小动态生成占位符（文档 13.5 ④）。 */
    public List<User> findByIds(List<Long> ids) {
        if (ids.isEmpty()) {
            return List.of();
        }
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        return DbUtil.queryList(
                SELECT + "WHERE id IN (" + placeholders + ") ORDER BY id",
                User.MAPPER, ids.toArray());
    }

    // ---------------- 增删改 ----------------

    public long insert(User u) {
        return DbUtil.insertReturningKey(
                "INSERT INTO users (username, password, nickname, age, balance, city, status) "
              + "VALUES (?,?,?,?,?,?,?)",
                u.username(), "hash_placeholder", u.nickname(),
                u.age(), u.balance(), u.city(), u.status());
    }

    public long insert(Connection conn, User u) {
        return DbUtil.insertReturningKey(conn,
                "INSERT INTO users (username, password, nickname, age, balance, city, status) "
              + "VALUES (?,?,?,?,?,?,?)",
                u.username(), "hash_placeholder", u.nickname(),
                u.age(), u.balance(), u.city(), u.status());
    }

    public int updateProfile(long id, String nickname, String city) {
        return DbUtil.update("UPDATE users SET nickname = ?, city = ? WHERE id = ?",
                nickname, city, id);
    }

    public int deleteById(long id) {
        return DbUtil.update("DELETE FROM users WHERE id = ?", id);
    }

    public int deleteByUsername(String username) {
        return DbUtil.update("DELETE FROM users WHERE username = ?", username);
    }

    // ---------------- 事务 ----------------

    /**
     * 转账。方法体就是文档 17.2 节那段逻辑，但 commit / rollback / 还原 autoCommit
     * 的模板代码全没了。
     */
    public void transfer(long fromId, long toId, BigDecimal amount) {
        DbUtil.inTransaction(conn -> {
            // 扣款：余额判断写进 WHERE，用影响行数判断成功与否（文档 6.4）
            int deducted = DbUtil.update(conn,
                    "UPDATE users SET balance = balance - ? WHERE id = ? AND balance >= ?",
                    amount, fromId, amount);
            if (deducted == 0) {
                throw new IllegalStateException("余额不足或账户不存在: id=" + fromId);
            }

            int added = DbUtil.update(conn,
                    "UPDATE users SET balance = balance + ? WHERE id = ?", amount, toId);
            if (added == 0) {
                throw new IllegalStateException("收款账户不存在: id=" + toId);
            }
            return null;
        });
    }

    /**
     * 按 id 大小顺序加锁的转账 —— 避免死锁（文档 10.10 规则 1）。
     * 多个事务按同一顺序访问资源，就不会互相等待。
     */
    public void transferOrdered(long fromId, long toId, BigDecimal amount) {
        long first = Math.min(fromId, toId);
        long second = Math.max(fromId, toId);

        DbUtil.inTransactionWithRetry(3, conn -> {
            // 先锁小 id 再锁大 id
            lockRow(conn, first);
            lockRow(conn, second);

            int deducted = DbUtil.update(conn,
                    "UPDATE users SET balance = balance - ? WHERE id = ? AND balance >= ?",
                    amount, fromId, amount);
            if (deducted == 0) {
                throw new IllegalStateException("余额不足或账户不存在: id=" + fromId);
            }
            DbUtil.update(conn,
                    "UPDATE users SET balance = balance + ? WHERE id = ?", amount, toId);
            return null;
        });
    }

    private void lockRow(Connection conn, long id) {
        DbUtil.queryOne(conn, "SELECT id FROM users WHERE id = ? FOR UPDATE",
                rs -> rs.getLong("id"), id);
    }
}
