import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

/**
 * 把前面所有章节串起来跑一遍。对应文档第 20.5 节。
 *
 * <p>连接池 + DAO + 事务，一个可以直接当项目模板用的最小数据访问层。
 *
 * <p>程序会还原它修改的数据，可以反复运行。
 */
public class DaoDemo {

    private static final String TEST_USER = "henry_dao_demo";

    public static void main(String[] args) {
        UserDao dao = new UserDao();

        // 先清掉上次可能残留的测试数据
        dao.deleteByUsername(TEST_USER);

        BigDecimal aliceBefore = dao.findById(1L).map(User::balance).orElse(null);
        BigDecimal bobBefore = dao.findById(2L).map(User::balance).orElse(null);
        if (aliceBefore == null || bobBefore == null) {
            System.out.println("没有测试数据，请先执行 sql/schema.sql 和 sql/seed.sql");
            return;
        }

        System.out.println("=== 1. 基础查询 ===");
        System.out.println("count()             = " + dao.count());
        System.out.println("totalBalance()      = " + dao.totalBalance());
        System.out.println("findById(1)         = " + dao.findById(1L).orElse(null));
        System.out.println("findByUsername(bob) = " + dao.findByUsername("bob")
                .map(User::nickname).orElse(null));
        System.out.println("findById(999)       = " + dao.findById(999L)
                + "   ← 查不到是 Optional.empty 不是 null");
        System.out.println("findByCity(北京)    = " + names(dao.findByCity("北京")));
        System.out.println("findByIds([1,3,5])  = " + names(dao.findByIds(List.of(1L, 3L, 5L))));

        System.out.println();
        System.out.println("=== 2. NULL 安全 ===");
        Optional<User> carol = dao.findByUsername("carol");
        System.out.println("carol.age()         = " + carol.map(User::age).orElse(null)
                + "   ← 是 null 不是 0（因为用了 Integer + getObject）");
        System.out.println("carol.createdAt()   = " + carol.map(User::createdAt).orElse(null)
                + "   ← LocalDateTime，没有时区换算");

        System.out.println();
        System.out.println("=== 3. 分页（ORDER BY created_at DESC, id DESC）===");
        for (int page = 1; page <= 3; page++) {
            System.out.println("findPage(" + page + ", 3)       = " + names(dao.findPage(page, 3)));
        }

        System.out.println();
        System.out.println("=== 4. 插入并拿自增主键 ===");
        long newId = dao.insert(User.toCreate(TEST_USER, "亨利", 29,
                new BigDecimal("500.00"), "成都"));
        System.out.println("insert()            = 新 id " + newId);
        System.out.println("count()             = " + dao.count());

        System.out.println();
        System.out.println("=== 5. 更新 ===");
        System.out.println("updateProfile()     = " + dao.updateProfile(newId, "小亨利", "重庆") + " 行");
        System.out.println("再查一次 nickname   = " + dao.findById(newId)
                .map(User::nickname).orElse(null));

        System.out.println();
        System.out.println("=== 6. 事务：转账成功 ===");
        System.out.println("转账前 alice=" + balance(dao, 1L) + "  bob=" + balance(dao, 2L));
        dao.transfer(1L, 2L, new BigDecimal("200.00"));
        System.out.println("转账 200 后 alice=" + balance(dao, 1L) + "  bob=" + balance(dao, 2L));

        System.out.println();
        System.out.println("=== 7. 事务：余额不足自动回滚 ===");
        try {
            dao.transfer(1L, 2L, new BigDecimal("99999.00"));
            System.out.println("居然成功了？不应该");
        } catch (DataAccessException e) {
            System.out.println("捕获 " + e.getClass().getSimpleName() + ": " + e.getMessage());
            System.out.println("  cause: " + e.getCause());
        }
        System.out.println("回滚后 alice=" + balance(dao, 1L) + "  bob=" + balance(dao, 2L)
                + "   ← 两边都没变");

        System.out.println();
        System.out.println("=== 8. 事务：收款账户不存在（扣款已执行但被回滚）===");
        try {
            dao.transfer(1L, 999L, new BigDecimal("100.00"));
        } catch (DataAccessException e) {
            System.out.println("捕获: " + e.getCause().getMessage());
        }
        System.out.println("回滚后 alice=" + balance(dao, 1L) + "   ← 扣款那一步被完整撤销");

        System.out.println();
        System.out.println("=== 9. 按 id 顺序加锁的转账（避免死锁）===");
        dao.transferOrdered(2L, 1L, new BigDecimal("50.00"));
        System.out.println("transferOrdered(2→1, 50) 完成");
        System.out.println("alice=" + balance(dao, 1L) + "  bob=" + balance(dao, 2L));

        System.out.println();
        System.out.println("=== 10. 安全防护：拒绝不带 WHERE 的全表操作 ===");
        try {
            DbUtil.update("DELETE FROM users");
            System.out.println("⚠ 居然执行了，防护失效");
        } catch (DataAccessException e) {
            System.out.println("DbUtil.update(\"DELETE FROM users\") → " + e.getMessage());
        }

        System.out.println();
        System.out.println("=== 11. 还原数据 ===");
        System.out.println("deleteById(" + newId + ")      = " + dao.deleteById(newId) + " 行");
        DbUtil.update("UPDATE users SET balance = ? WHERE id = ?", aliceBefore, 1L);
        DbUtil.update("UPDATE users SET balance = ? WHERE id = ?", bobBefore, 2L);
        System.out.println("count()             = " + dao.count());
        System.out.println("alice=" + balance(dao, 1L) + "  bob=" + balance(dao, 2L)
                + "   ← 已还原");

        System.out.println();
        System.out.println("=== 12. 连接池状态 ===");
        DataSourceProvider.printPoolState("跑完之后");
    }

    private static List<String> names(List<User> users) {
        return users.stream().map(User::username).toList();
    }

    private static BigDecimal balance(UserDao dao, long id) {
        return dao.findById(id).map(User::balance).orElse(null);
    }
}
