import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Random;

/**
 * 四种拷贝写法：慢的根源往往在“没有缓冲”，而且读、写两端都要缓冲。
 * 结论：逐字节 + 无缓冲不是“慢一点”，是慢几千倍。
 */
public class CopyCompare {
    static final int SIZE = 4 * 1024 * 1024; // 4 MB

    public static void main(String[] args) throws Exception {
        Path src = Paths.get("data", "big.bin");
        Files.createDirectories(src.getParent());
        if (!Files.exists(src) || Files.size(src) != SIZE) {
            byte[] data = new byte[SIZE];
            new Random(42).nextBytes(data);
            Files.write(src, data);
        }

        System.out.println("源文件: " + Files.size(src) / 1024 / 1024 + " MB");

        long t1 = copy(src, Paths.get("data", "c1.bin"), false, false);
        long t2 = copy(src, Paths.get("data", "c2.bin"), true, false);
        long t3 = copy(src, Paths.get("data", "c3.bin"), true, true);
        long t4 = copyWithBuffer(src, Paths.get("data", "c4.bin"));

        System.out.printf("逐字节，两端都不缓冲          : %6d ms%n", t1);
        System.out.printf("只缓冲输入，输出仍逐字节      : %6d ms%n", t2);
        System.out.printf("两端都缓冲                    : %6d ms%n", t3);
        System.out.printf("自己用 byte[8192] 缓冲        : %6d ms%n", t4);

        for (String f : new String[]{"c1.bin", "c2.bin", "c3.bin", "c4.bin"}) {
            System.out.println(f + " 大小一致? " + (Files.size(Paths.get("data", f)) == SIZE));
        }
    }

    static long copy(Path src, Path dst, boolean bufferIn, boolean bufferOut) throws Exception {
        long start = System.nanoTime();
        try (InputStream rawIn = new FileInputStream(src.toFile());
             OutputStream rawOut = new FileOutputStream(dst.toFile());
             InputStream in = bufferIn ? new BufferedInputStream(rawIn) : rawIn;
             OutputStream out = bufferOut ? new BufferedOutputStream(rawOut) : rawOut) {
            int b;
            while ((b = in.read()) != -1) {
                out.write(b);
            }
        }
        return (System.nanoTime() - start) / 1_000_000;
    }

    static long copyWithBuffer(Path src, Path dst) throws Exception {
        long start = System.nanoTime();
        try (InputStream in = new FileInputStream(src.toFile());
             OutputStream out = new FileOutputStream(dst.toFile())) {
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
        }
        return (System.nanoTime() - start) / 1_000_000;
    }
}
