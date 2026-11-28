import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 综合案例：流式分析日志文件。
 * 需求：统计各级别条数、出现最多的 3 条错误消息、跳过空行和格式非法行，
 * 且内存占用与文件大小无关（不 readAllLines）。
 */
public class LogAnalyzer {
    public static void main(String[] args) throws Exception {
        Path p = Paths.get("data", "app.log");
        Files.createDirectories(p.getParent());
        Files.writeString(p, """
                2026-11-28 10:00:01 INFO  start
                2026-11-28 10:00:02 DEBUG loading config

                2026-11-28 10:00:03 WARN  cache miss
                2026-11-28 10:00:04 ERROR db timeout
                this line is broken
                2026-11-28 10:00:05 ERROR db timeout
                2026-11-28 10:00:06 ERROR null pointer
                2026-11-28 10:00:07 INFO  done
                """, StandardCharsets.UTF_8);

        Map<String, Integer> levelCount = new HashMap<>();
        Map<String, Integer> errorCount = new HashMap<>();
        int total = 0, bad = 0, blank = 0;

        try (BufferedReader br = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            String line;
            while ((line = br.readLine()) != null) {
                if (line.isBlank()) {
                    blank++;
                    continue;
                }
                total++;
                // 格式：日期 时间 LEVEL message
                String[] parts = line.split("\\s+", 4);
                if (parts.length < 4
                        || !parts[0].matches("\\d{4}-\\d{2}-\\d{2}")
                        || !parts[1].matches("\\d{2}:\\d{2}:\\d{2}")
                        || !Set.of("DEBUG", "INFO", "WARN", "ERROR").contains(parts[2])) {
                    bad++;
                    continue;
                }
                String level = parts[2];
                String msg = parts[3];
                levelCount.merge(level, 1, Integer::sum);
                if ("ERROR".equals(level)) {
                    errorCount.merge(msg, 1, Integer::sum);
                }
            }
        }

        System.out.println("总行数(不含空行) = " + total + "，空行 = " + blank + "，格式错误 = " + bad);
        System.out.println("级别统计 = " + levelCount);

        List<Map.Entry<String, Integer>> top = new ArrayList<>(errorCount.entrySet());
        top.sort(Map.Entry.<String, Integer>comparingByValue().reversed()
                .thenComparing(Map.Entry.comparingByKey()));
        System.out.println("Top 3 错误:");
        top.stream().limit(3).forEach(e ->
                System.out.printf("  %-15s %d 次%n", e.getKey(), e.getValue()));
    }
}
