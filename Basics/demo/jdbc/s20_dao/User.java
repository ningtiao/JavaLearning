import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 用户。对应文档第 20.2 节。
 *
 * <p>用 record 而不是传统 JavaBean：不可变、equals/hashCode/toString 全自动。
 * 查询结果本来就不该被改。
 *
 * <p>注意所有可能为 NULL 的列都用包装类型（Integer 而不是 int），
 * 否则 rs.getInt 会把 NULL 读成 0（文档 15.4）。
 */
public record User(
        Long id,
        String username,
        String nickname,
        Integer age,
        BigDecimal balance,
        String city,
        Integer status,
        LocalDateTime createdAt) {

    /** 复用的列清单，保证 SQL 里选的列和 MAPPER 读的列一致 */
    public static final String COLUMNS =
            "id, username, nickname, age, balance, city, status, created_at";

    /** 映射规则只写一次 */
    public static final RowMapper<User> MAPPER = rs -> new User(
            rs.getObject("id", Long.class),
            rs.getString("username"),
            rs.getString("nickname"),
            rs.getObject("age", Integer.class),              // NULL 安全
            rs.getBigDecimal("balance"),                     // 钱用 BigDecimal
            rs.getString("city"),
            rs.getObject("status", Integer.class),
            rs.getObject("created_at", LocalDateTime.class)  // DATETIME ↔ LocalDateTime
    );

    /** 新建用户用的构造（id 和 createdAt 由数据库生成） */
    public static User toCreate(String username, String nickname, Integer age,
                                BigDecimal balance, String city) {
        return new User(null, username, nickname, age, balance, city, 1, null);
    }
}
