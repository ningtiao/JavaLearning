import java.io.BufferedReader;
import java.io.Closeable;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * try-with-resources：关闭顺序、异常抑制。
 * 结论：只要是 Closeable/AutoCloseable，就放进 try 的括号里，别手写 finally。
 */
public class ResourceDemo {
    public static void main(String[] args) throws Exception {
        Path p = Paths.get("data", "r.txt");
        Files.createDirectories(p.getParent());
        Files.writeString(p, "hello\n", StandardCharsets.UTF_8);

        // 1. 多个资源：按声明的逆序关闭；close 抛异常同样会被抛出
        try (Res a = new Res("A"); Res b = new Res("B")) {
            System.out.println("body");
        } catch (IOException e) {
            System.out.println("捕获: " + e.getMessage());
        }

        // 2. body 抛异常 + close 也抛异常：close 的异常被抑制，挂在主异常上
        try (Res c = new Res("C")) {
            throw new IllegalStateException("业务异常");
        } catch (IllegalStateException e) {
            System.out.println("捕获: " + e.getMessage());
            for (Throwable s : e.getSuppressed()) {
                System.out.println("  被抑制: " + s);
            }
        }

        // 3. 实际读写：不用 finally，也不用手动 close
        try (BufferedReader br = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            System.out.println("读出: " + br.readLine());
        }
    }

    static class Res implements Closeable {
        final String name;

        Res(String name) {
            this.name = name;
            System.out.println("open " + name);
        }

        @Override
        public void close() throws IOException {
            System.out.println("close " + name);
            throw new IOException("close-" + name + " 失败");
        }
    }
}
