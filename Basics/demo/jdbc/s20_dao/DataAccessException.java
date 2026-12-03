/**
 * 把受检的 SQLException 包成运行时异常，并带上出错的 SQL。
 * 对应文档第 20.3 节。
 *
 * <p>为什么要包：SQLException 是受检异常，每一层都要 throws 或 try，污染整个调用链。
 * 而数据库异常绝大多数是不可恢复的，catch 了也只能往上抛。
 * Spring 的 DataAccessException 就是这么做的。
 */
public class DataAccessException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
