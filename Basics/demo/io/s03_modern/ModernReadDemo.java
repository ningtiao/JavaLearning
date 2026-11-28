import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;
import java.util.stream.Stream;

/**
 * JDK 7/8/11 之后的现代读法：Files 工具类。
 * 一行代码解决 90% 的场景，而且默认就是 UTF-8（JDK 18+ 的 readString 默认 UTF-8）。
 */
public class ModernReadDemo {
    public static void main(String[] args) throws Exception {
        Path p = Paths.get("data", "modern.txt");
        Files.createDirectories(p.getParent());
        Files.writeString(p, "第一行\n第二行\n第三行\n", StandardCharsets.UTF_8);

        // 1. 小文件一次读完（JDK 11+）
        String all = Files.readString(p, StandardCharsets.UTF_8);
        System.out.println("readString 长度 = " + all.length());

        // 2. 按行读成 List（小文件）
        List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
        System.out.println("readAllLines   = " + lines);

        // 3. 按行流式处理（大文件推荐，惰性读取）
        try (Stream<String> stream = Files.lines(p, StandardCharsets.UTF_8)) {
            long count = stream.filter(s -> s.contains("二")).count();
            System.out.println("lines() 过滤后 = " + count);
        }

        // 4. 需要 BufferedReader 的 API 时
        try (BufferedReader br = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            System.out.println("newBufferedReader 第一行 = " + br.readLine());
        }

        // 5. 用 InputStream 也行（读二进制/交给别的库）
        try (var in = Files.newInputStream(p)) {
            System.out.println("newInputStream 首字节 = " + in.read());
        }

        // 6. 写文件（对照记忆）
        Path out = Paths.get("data", "out.txt");
        Files.writeString(out, "hello", StandardCharsets.UTF_8);
        Files.write(out, List.of("a", "b"), StandardCharsets.UTF_8);
        System.out.println("写完后 out.txt = " + Files.readString(out).replace("\n", "\\n"));
    }
}
