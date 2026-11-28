import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * 两个最容易写错的返回值：
 * 1) read(byte[]) 返回“读了多少个”，不是缓冲区大小；
 * 2) available() 返回“还能不能立刻读”，不是文件总大小，也不能拿来循环判断 EOF。
 */
public class ReadReturnDemo {
    public static void main(String[] args) throws Exception {
        Path p = Paths.get("data", "ten.txt");
        Files.createDirectories(p.getParent());
        Files.writeString(p, "0123456789", StandardCharsets.UTF_8);

        System.out.println("文件长度 = " + Files.size(p));
        try (InputStream in = new FileInputStream(p.toFile())) {
            System.out.println("刚打开 available() = " + in.available());
            byte[] buf = new byte[4];
            int n = in.read(buf);
            System.out.println("第一次 read(byte[4]) = " + n + "，内容 " +
                    new String(buf, 0, n, StandardCharsets.UTF_8));
            System.out.println("读 4 字节后 available() = " + in.available());
            n = in.read(buf);
            System.out.println("第二次 read = " + n);
            n = in.read(buf);
            System.out.println("第三次 read = " + n);
            System.out.println("第四次（EOF）read = " + in.read());
        }

        // 用 available() 当循环条件：文件正好读完时可能提前退出，网络流上更不可靠
        System.out.println("\n用 available() 循环（不推荐）:");
        try (InputStream in = new FileInputStream(p.toFile())) {
            int total = 0;
            while (in.available() > 0) {
                total += in.read(new byte[3]);
            }
            System.out.println("  读到 " + total + " 字节，看起来“对”，但换个大文件/网络流就可能少读");
        }

        // 正确姿势：只有 read 返回 -1 才是 EOF
        try (InputStream in = new FileInputStream(p.toFile())) {
            byte[] buf = new byte[3];
            int r, total = 0;
            while ((r = in.read(buf)) != -1) {
                total += r;
            }
            System.out.println("  read != -1 读到 " + total + " 字节");
        }

        // read() 返回 int：为什么不是 byte？因为 byte 装不下 -1 以外的 0~255
        try (InputStream in = new FileInputStream(p.toFile())) {
            int b = in.read();
            System.out.println("\n第一个字节 read() = " + b + "，强转 byte 后 = " + (byte) b);
        }
    }
}
