import java.io.IOException;
import java.io.InputStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 从 classpath / jar 里读文件，以及中文路径、相对路径的注意事项。
 * 注意：本 demo 用当前目录模拟资源，真实项目应放 src/main/resources。
 */
public class PathAndClasspathDemo {
    public static void main(String[] args) throws Exception {
        // 1. 相对路径的基准是“启动 JVM 时的工作目录”，不是 .java 文件所在目录
        System.out.println("user.dir = " + System.getProperty("user.dir"));
        Path p = Paths.get("data", "路径 测试.txt");
        Files.createDirectories(p.getParent());
        Files.writeString(p, "中文文件名也没问题", StandardCharsets.UTF_8);
        System.out.println("读取 = " + Files.readString(p, StandardCharsets.UTF_8));

        // 2. 路径规范化：.. 和 . 不影响真实指向
        Path messy = Paths.get("data", "..", "data", ".", "路径 测试.txt");
        System.out.println("normalize = " + messy.normalize());
        System.out.println("存在? " + Files.exists(messy));

        // 3. 遍历目录，只读普通文件
        System.out.println("data 目录下:");
        try (var s = Files.list(Paths.get("data"))) {
            s.filter(Files::isRegularFile)
             .limit(5)
             .forEach(f -> System.out.println("  " + f.getFileName()));
        }
    }

    /** 从 classpath 读，打成 jar 之后同样有效。 */
    static String readResource(String name) throws IOException {
        try (InputStream in = PathAndClasspathDemo.class.getResourceAsStream("/" + name)) {
            if (in == null) {
                throw new IOException("资源不存在: " + name);
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** 读网络资源：记得设超时，否则可能永久阻塞。 */
    static String readUrl(String url) throws IOException {
        URL u = new URL(url);
        try (InputStream in = u.openStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
