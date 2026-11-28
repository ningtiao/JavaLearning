import java.io.FileInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 字节流最原始的读法：read() 与 read(byte[])。
 * 重点：read() 返回 int（0~255），EOF 返回 -1；read(byte[]) 返回本次读到的字节数。
 */
public class ByteStreamDemo {
    public static void main(String[] args) throws Exception {
        Path p = Paths.get("data", "hello.txt");
        Files.createDirectories(p.getParent());
        Files.writeString(p, "Hi, 文件!", StandardCharsets.UTF_8);

        System.out.println("文件字节数 = " + Files.size(p));

        System.out.print("逐字节十六进制: ");
        try (InputStream in = new FileInputStream(p.toFile())) {
            int b;
            while ((b = in.read()) != -1) {   // 注意是 int，不是 byte
                System.out.printf("%02X ", b);
            }
            System.out.println();
        }

        // read(byte[]) 的返回值才是“这次真正读了多少”，最后一次通常小于数组长度
        System.out.println("read(byte[]) 每次的返回值:");
        try (InputStream in = new FileInputStream(p.toFile())) {
            byte[] buf = new byte[4];
            int n;
            while ((n = in.read(buf)) != -1) {
                System.out.printf("  n=%d, 内容=%s%n", n,
                        new String(buf, 0, n, StandardCharsets.UTF_8));
            }
        }

        // 错误示范：把缓冲区整个转成字符串，最后一次会带出上一次的残留数据
        System.out.println("错误示范（忽略 n）:");
        try (InputStream in = new FileInputStream(p.toFile())) {
            byte[] buf = new byte[4];
            int n;
            while ((n = in.read(buf)) != -1) {
                System.out.println("  " + new String(buf, StandardCharsets.UTF_8));
            }
        }
    }
}
