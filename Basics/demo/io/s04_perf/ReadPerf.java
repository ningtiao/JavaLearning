import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.InputStream;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Random;
import java.util.Scanner;

/**
 * 读同一个 8 MB 文件，七种方式横评。
 * 数字只反映量级，不同机器会有差异，但相对关系很稳定。
 */
public class ReadPerf {
    static final int SIZE = 8 * 1024 * 1024;

    public static void main(String[] args) throws Exception {
        Path p = Paths.get("data", "read8m.txt");
        Files.createDirectories(p.getParent());
        if (!Files.exists(p) || Files.size(p) < SIZE) {
            StringBuilder sb = new StringBuilder(SIZE / 40 + 1);
            Random r = new Random(7);
            while (sb.length() < SIZE) {
                sb.append("2026-11-28 15:28:32 INFO  traceId=")
                  .append(Integer.toHexString(r.nextInt()))
                  .append(" 用户=张三 操作=查询订单 耗时=12ms\n");
            }
            Files.writeString(p, sb, StandardCharsets.UTF_8);
        }
        long size = Files.size(p);
        System.out.printf("文件 = %.1f MB%n", size / 1024.0 / 1024.0);
        System.out.println("（首次运行含 JIT 预热，数字看量级即可）\n");

        // 预热一次
        readAllBytes(p);

        System.out.printf("Files.readAllBytes        : %5d ms%n", time(() -> readAllBytes(p)));
        System.out.printf("Files.readString           : %5d ms%n", time(() -> readString(p)));
        System.out.printf("FileInputStream 单字节     : %5d ms%n", time(() -> readSingleByte(p)));
        System.out.printf("FileInputStream byte[8192] : %5d ms%n", time(() -> readBuffer(p)));
        System.out.printf("BufferedInputStream 单字节 : %5d ms%n", time(() -> readBuffered(p)));
        System.out.printf("BufferedReader readLine    : %5d ms%n", time(() -> readLines(p)));
        System.out.printf("FileChannel + ByteBuffer   : %5d ms%n", time(() -> readChannel(p)));
        System.out.printf("Scanner nextLine           : %5d ms%n", time(() -> readScanner(p)));
    }

    interface Task {
        long run() throws Exception;
    }

    static long time(Task t) throws Exception {
        // 每次调用前手动 GC 扰动太大，这里只测单次，注释说明即可
        long s = System.nanoTime();
        t.run();
        return (System.nanoTime() - s) / 1_000_000;
    }

    static long readAllBytes(Path p) throws Exception {
        return Files.readAllBytes(p).length;
    }

    static long readString(Path p) throws Exception {
        return Files.readString(p, StandardCharsets.UTF_8).length();
    }

    static long readSingleByte(Path p) throws Exception {
        long n = 0;
        try (InputStream in = new FileInputStream(p.toFile())) {
            while (in.read() != -1) {
                n++;
            }
        }
        return n;
    }

    static long readBuffer(Path p) throws Exception {
        long n = 0;
        try (InputStream in = new FileInputStream(p.toFile())) {
            byte[] buf = new byte[8192];
            int r;
            while ((r = in.read(buf)) != -1) {
                n += r;
            }
        }
        return n;
    }

    static long readBuffered(Path p) throws Exception {
        long n = 0;
        try (InputStream in = new BufferedInputStream(new FileInputStream(p.toFile()))) {
            while (in.read() != -1) {
                n++;
            }
        }
        return n;
    }

    static long readLines(Path p) throws Exception {
        long n = 0;
        try (BufferedReader br = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            while (br.readLine() != null) {
                n++;
            }
        }
        return n;
    }

    static long readChannel(Path p) throws Exception {
        long n = 0;
        try (var ch = java.nio.channels.FileChannel.open(p)) {
            var buf = java.nio.ByteBuffer.allocate(8192);
            while (ch.read(buf) != -1) {
                n += buf.position();
                buf.clear();
            }
        }
        return n;
    }

    static long readScanner(Path p) throws Exception {
        long n = 0;
        try (Scanner sc = new Scanner(p, StandardCharsets.UTF_8)) {
            while (sc.hasNextLine()) {
                sc.nextLine();
                n++;
            }
        }
        return n;
    }
}
