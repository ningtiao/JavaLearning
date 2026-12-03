import java.sql.ResultSet;
import java.sql.SQLException;

/**
 * 把 ResultSet 的「当前行」映射成一个对象。对应文档第 20.2 节。
 *
 * <p>实现里不要调用 rs.next() —— 游标的推进由 DbUtil 负责。
 */
@FunctionalInterface
public interface RowMapper<T> {
    T map(ResultSet rs) throws SQLException;
}
