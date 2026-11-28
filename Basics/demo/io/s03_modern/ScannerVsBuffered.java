import java.io.BufferedReader;
import java.io.FileReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Scanner;

/**
 * 逐行读 20 万行，比较 BufferedReader / Files.lines / Scanner。
 * Scanner 慢的根源：每读一个 token 都要做正则匹配。
 */
public class ScannerVsBuffered {
    static final int LINES = 200_000;

    public static void main(String[] args) throws Exception {
        Path p = Paths.get("data", "lines20w.txt");
        Files.createDirectories(p.getParent());
        if (!Files.exists(p)) {
            StringBuilder sb = new StringBuilder(LINES * 16);
            for (int i = 0; i < LINES; i++) {
                sb.append("2026-11-28 INFO  user=").append(i % 1000)
                  .append(" msg=ok\n");
            }
            Files.writeString(p, sb, StandardCharsets.UTF_8);
        }
        System.out.println("行数 = " + LINES + "，文件 = " + Files.size(p) / 1024 + " KB");

        // 预热
        countBuffered(p);
        countScanner(p);

        long t1 = time(() -> countBuffered(p));
        long t2 = time(() -> countFilesLines(p));
        long t3 = time(() -> countScanner(p));

        System.out.printf("BufferedReader.readLine : %5d ms%n", t1);
        System.out.printf("Files.lines + count    : %5d ms%n", t2);
        System.out.printf("Scanner.nextLine       : %5d ms%n", t3);
    }

    static long time(ThrowingRunnable r) throws Exception {
        long s = System.nanoTime();
        r.run();
        return (System.nanoTime() - s) / 1_000_000;
    }

    interface ThrowingRunnable {
        void run() throws Exception;
    }

    static int countBuffered(Path p) throws Exception {
        int n = 0;
        // 这里故意用 FileReader 展示老写法；生产请显式指定编码
        try (BufferedReader br = new BufferedReader(new FileReader(p.toFile()))) {
            while (br.readLine() != null) {
                n++;
            }
        }
        return n;
    }

    static long countFilesLines(Path p) throws Exception {
        try (var s = Files.lines(p, StandardCharsets.UTF_8)) {
            return s.count();
        }
    }

    static int countScanner(Path p) throws Exception {
        int n = 0;
        try (Scanner sc = new Scanner(p, StandardCharsets.UTF_8)) {
            while (sc.hasNextLine()) {
                sc.nextLine();
                n++;
            }
        }
        return n;
    }
}
