import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

/**
 * 读取数据库配置。对应文档第 12.3 节。
 *
 * <p>重点：密码不写在代码里。按 classpath → 工作目录 → 上一级目录的顺序找 db.properties，
 * 都找不到就抛一个说清楚该干什么的异常，而不是让后面莫名其妙地 NPE。
 */
public final class DbConfig {

    private static final String FILE_NAME = "db.properties";
    private static final Properties P = new Properties();

    static {
        // ① classpath（java -cp . 时能命中）
        try (InputStream in = DbConfig.class.getResourceAsStream("/" + FILE_NAME)) {
            if (in != null) {
                P.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            }
        } catch (IOException e) {
            throw new UncheckedIOException("从 classpath 读取 " + FILE_NAME + " 失败", e);
        }

        // ② 工作目录和上一级（方便从 demo/jdbc 或 demo/jdbc/build 里运行）
        if (P.isEmpty()) {
            Path found = null;
            for (Path candidate : new Path[]{
                    Path.of(FILE_NAME),
                    Path.of("..", FILE_NAME),
                    Path.of("..", "..", FILE_NAME)}) {
                if (Files.exists(candidate)) {
                    found = candidate;
                    break;
                }
            }
            if (found == null) {
                throw new IllegalStateException("""
                        找不到 db.properties。

                        请在 demo/jdbc/ 目录下执行：
                            cp db.properties.example db.properties
                        然后编辑 db.properties 填入你的 MySQL 密码。
                        """);
            }
            try (Reader r = Files.newBufferedReader(found, StandardCharsets.UTF_8)) {
                P.load(r);
            } catch (IOException e) {
                throw new UncheckedIOException("读取 " + found + " 失败", e);
            }
        }
    }

    public static String url()      { return require("jdbc.url"); }
    public static String username() { return require("jdbc.username"); }
    public static String password() { return require("jdbc.password"); }

    private static String require(String key) {
        String v = P.getProperty(key);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException("db.properties 缺少配置项: " + key);
        }
        return v;
    }

    private DbConfig() {}
}
