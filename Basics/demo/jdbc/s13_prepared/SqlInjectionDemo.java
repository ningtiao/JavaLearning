import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * SQL 注入的实际演示。对应文档第 13 节。
 *
 * <p>这个程序会真的用 Statement 拼接出一条被注入的 SQL 并执行，
 * 让你看到「不知道任何密码也能登录成功、还顺带拿到全表数据」。
 * 然后换成 PreparedStatement，同样的输入什么也查不到。
 *
 * <p>只在本地 demo 库上运行。
 */
public class SqlInjectionDemo {

    /** 经典的注入载荷：闭合引号 + 恒真条件 + 行注释把后面的密码判断干掉 */
    private static final String PAYLOAD = "' OR '1'='1' -- ";

    public static void main(String[] args) throws Exception {
        try (Connection conn = Db.open()) {

            System.out.println("##### 一、用 Statement 拼接字符串（有漏洞）#####");
            System.out.println();
            loginByStatement(conn, "alice", "hash_x");
            loginByStatement(conn, PAYLOAD, "随便什么密码");

            System.out.println("##### 二、用 PreparedStatement（安全）#####");
            System.out.println();
            loginByPrepared(conn, "alice", "hash_x");
            loginByPrepared(conn, PAYLOAD, "随便什么密码");

            System.out.println("##### 三、为什么 PreparedStatement 能防住 #####");
            System.out.println("""
                    SQL 的「结构」和「数据」分两次发给服务器：
                      ① prepareStatement(sql) 把带 ? 的模板发过去，MySQL 解析完语法树就定型了
                      ② executeQuery() 只把参数值填到 ? 的位置上
                    第 ② 步传过去的东西只能是一个值，没有机会变成语法结构的一部分。
                    所以引号、-- 、分号全都失去特殊含义。这不是转义，是根本不走同一条路。
                    """);

            System.out.println("##### 四、? 占不了的位置：ORDER BY 字段名 #####");
            System.out.println();
            // 排序字段只能拼字符串，所以必须用白名单（文档 13.5 ③）
            for (String field : new String[]{"balance", "username", "'; DROP TABLE users; -- "}) {
                System.out.println("请求排序字段: " + field);
                System.out.println("  白名单过滤后实际使用: " + safeOrderBy(field));
            }
            System.out.println();

            System.out.println("##### 五、IN (?) 不能传集合，要动态生成占位符 #####");
            System.out.println();
            findByIds(conn, List.of(1L, 3L, 5L));
        }
    }

    // ------------------------------------------------------------------
    // 有漏洞的写法
    // ------------------------------------------------------------------
    private static void loginByStatement(Connection conn, String username, String password)
            throws SQLException {
        String sql = "SELECT id, username FROM users WHERE username = '" + username
                   + "' AND password = '" + password + "'";
        System.out.println("输入 username = [" + username + "]");
        System.out.println("拼出的 SQL    : " + sql);

        List<String> hit = new ArrayList<>();
        try (Statement st = conn.createStatement();
             ResultSet rs = st.executeQuery(sql)) {
            while (rs.next()) {
                hit.add(rs.getString("username"));
            }
        }
        System.out.println("命中 " + hit.size() + " 行: " + hit);
        if (!hit.isEmpty() && username.contains("OR")) {
            System.out.println("  ⚠ 不知道任何密码就登录成功了，而且拿到了全表数据");
        }
        System.out.println();
    }

    // ------------------------------------------------------------------
    // 安全的写法
    // ------------------------------------------------------------------
    private static void loginByPrepared(Connection conn, String username, String password)
            throws SQLException {
        String sql = "SELECT id, username FROM users WHERE username = ? AND password = ?";
        System.out.println("输入 username = [" + username + "]");
        System.out.println("SQL 模板      : " + sql);

        List<String> hit = new ArrayList<>();
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, username);      // 下标从 1 开始，不是 0
            ps.setString(2, password);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    hit.add(rs.getString("username"));
                }
            }
        }
        System.out.println("命中 " + hit.size() + " 行: " + hit);
        if (hit.isEmpty() && username.contains("OR")) {
            System.out.println("  ✓ 整个字符串被当作一个普通用户名去匹配，没有这个用户");
        }
        System.out.println();
    }

    // ------------------------------------------------------------------
    // 动态排序字段：白名单
    // ------------------------------------------------------------------
    private static final java.util.Set<String> SORTABLE =
            java.util.Set.of("id", "username", "balance", "created_at");

    private static String safeOrderBy(String field) {
        return SORTABLE.contains(field) ? field : "id";
    }

    // ------------------------------------------------------------------
    // IN 查询：按集合大小动态生成 ?,?,?
    // ------------------------------------------------------------------
    private static void findByIds(Connection conn, List<Long> ids) throws SQLException {
        if (ids.isEmpty()) {
            return;
        }
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        String sql = "SELECT id, username FROM users WHERE id IN (" + placeholders + ") ORDER BY id";
        System.out.println("SQL 模板: " + sql);

        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            for (int i = 0; i < ids.size(); i++) {
                ps.setLong(i + 1, ids.get(i));          // 注意 i + 1
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    System.out.println("  " + rs.getLong("id") + " " + rs.getString("username"));
                }
            }
        }
    }
}
