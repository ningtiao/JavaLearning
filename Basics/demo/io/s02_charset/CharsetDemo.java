import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 编码：同样的字节，用不同字符集解码，结果完全不同。
 * 演示 1) 平台默认编码 2) 指定 UTF-8 3) 用 GBK 解 UTF-8 的乱码。
 */
public class CharsetDemo {
    public static void main(String[] args) throws Exception {
        System.out.println("file.encoding      = " + System.getProperty("file.encoding"));
        System.out.println("Charset.default    = " + Charset.defaultCharset());
        System.out.println("JDK 18+ 默认已是 UTF-8，但显式指定永远更安全");
        System.out.println();

        Path p = Paths.get("data", "cn.txt");
        Files.createDirectories(p.getParent());
        Files.writeString(p, "中文测试\n", StandardCharsets.UTF_8);

        System.out.println("UTF-8 字节: " + Files.size(p) + " 字节（4 个汉字 × 3 + 换行 1）");

        String right = Files.readString(p, StandardCharsets.UTF_8);
        System.out.println("用 UTF-8 读 : " + right.strip());

        String wrong = Files.readString(p, Charset.forName("GBK"));
        System.out.println("用 GBK  读 : " + wrong.strip() + "   <-- 乱码");

        // 老写法：FileReader 用平台默认编码，无法指定；要用 InputStreamReader 包一层
        try (BufferedReader br = new BufferedReader(
                new InputStreamReader(new FileInputStream(p.toFile()), StandardCharsets.UTF_8))) {
            System.out.println("InputStreamReader 显式 UTF-8 : " + br.readLine());
        }

        // 解码错误的典型异常：字节序列在该字符集里不合法
        Path bad = Paths.get("data", "bad_utf8.txt");
        Files.write(bad, new byte[]{(byte) 0xC3, (byte) 0x28});
        try {
            Files.readString(bad, StandardCharsets.UTF_8);
        } catch (Exception e) {
            System.out.println("非法 UTF-8 字节 -> " + e.getClass().getSimpleName());
        }
    }
}
