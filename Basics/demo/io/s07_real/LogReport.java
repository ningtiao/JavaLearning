import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;

/**
 * 场景二：大日志文件统计。
 *
 * 需求：统计总行数、各级别数量、按小时分布、出现最多的 3 条 ERROR。
 * 关键：全程只读一遍、只保留聚合结果，内存占用与文件大小无关，
 * 所以 100 MB 的日志也不会 OOM。
 */
public class LogReport {
    public static void main(String[] args) throws Exception {
        Path p = Path.of("data", "app.log");
        generate(p, 50_000);

        Map<String, Integer> levelCount = new TreeMap<>();
        Map<String, Integer> hourCount = new TreeMap<>();
        Map<String, Integer> errorMsg = new HashMap<>();
        int total = 0;
        int bad = 0;

        try (BufferedReader br = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    continue;
                }
                total++;

                // 格式：yyyy-MM-dd HH:mm:ss LEVEL message
                String[] f = line.split("\\s+", 4);
                if (f.length < 4
                        || !f[0].matches("\\d{4}-\\d{2}-\\d{2}")
                        || !f[1].matches("\\d{2}:\\d{2}:\\d{2}")) {
                    bad++;
                    continue;
                }

                levelCount.merge(f[2], 1, Integer::sum);
                hourCount.merge(f[1].substring(0, 2), 1, Integer::sum);
                if ("ERROR".equals(f[2])) {
                    errorMsg.merge(f[3], 1, Integer::sum);
                }
            }
        }

        System.out.println("文件 = " + Files.size(p) / 1024 + " KB，总行数 = " + total
                + "，格式错误 = " + bad);
        System.out.println("级别统计 = " + levelCount);
        System.out.println("按小时分布 = " + hourCount);

        System.out.println("Top 3 错误:");
        errorMsg.entrySet().stream()
                .sorted(Map.Entry.<String, Integer>comparingByValue().reversed())
                .limit(3)
                .forEach(e -> System.out.printf("  %-12s %d 次%n", e.getKey(), e.getValue()));
    }

    /** 造一份 5 万行的日志用于演示；真实项目里这步不存在。 */
    static void generate(Path p, int lines) throws Exception {
        Files.createDirectories(p.getParent());
        String[] levels = {"INFO", "INFO", "INFO", "DEBUG", "WARN", "ERROR"};
        String[] errors = {"db timeout", "null pointer", "disk full", "db timeout"};
        Random r = new Random(42);

        StringBuilder sb = new StringBuilder(lines * 48);
        for (int i = 0; i < lines; i++) {
            if (r.nextInt(100) == 0) {
                sb.append("this line is broken ").append(i).append('\n');
                continue;
            }
            int hour = 8 + r.nextInt(10);
            String level = levels[r.nextInt(levels.length)];
            sb.append("2026-11-28 ")
              .append(String.format("%02d:%02d:%02d", hour, r.nextInt(60), r.nextInt(60)))
              .append(' ').append(level).append(' ')
              .append("ERROR".equals(level) ? errors[r.nextInt(errors.length)] : "request ok")
              .append('\n');
        }
        Files.writeString(p, sb, StandardCharsets.UTF_8);
    }
}
