import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.math.BigDecimal;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 场景三：把 GBK 的 CSV 清洗成 UTF-8 再导入。
 *
 * 需求：读 GBK 编码的 CSV，跳过表头和空行，校验 id/name/amount，
 * 合法行写到新文件，非法行打印行号并跳过。
 * 注意：这里不处理引号转义，生产环境请用 OpenCSV / commons-csv，
 * 本例只演示文件读取与编码转换。
 */
public class CsvImport {
    public static void main(String[] args) throws Exception {
        Path src = Path.of("data", "users_gbk.csv");
        Path dst = Path.of("data", "users_utf8.csv");
        generate(src);

        int ok = 0;
        int bad = 0;
        // 读用 GBK，写用 UTF-8：编码在“入口”统一转掉
        try (BufferedReader br = Files.newBufferedReader(src, Charset.forName("GBK"));
             BufferedWriter bw = Files.newBufferedWriter(dst, StandardCharsets.UTF_8)) {

            bw.write("id,name,amount");
            bw.newLine();

            String line;
            int lineNo = 0;
            while ((line = br.readLine()) != null) {
                lineNo++;
                if (lineNo == 1 || line.isBlank()) {
                    continue;   // 表头、空行
                }
                String[] f = line.split(",", -1);
                try {
                    if (f.length != 3) {
                        throw new IllegalArgumentException("列数=" + f.length);
                    }
                    long id = Long.parseLong(f[0].strip());
                    String name = f[1].strip();
                    if (name.isEmpty()) {
                        throw new IllegalArgumentException("name 为空");
                    }
                    BigDecimal amount = new BigDecimal(f[2].strip());
                    bw.write(id + "," + name + "," + amount.toPlainString());
                    bw.newLine();
                    ok++;
                } catch (RuntimeException e) {
                    bad++;
                    System.out.printf("第 %d 行跳过: %s（%s）%n", lineNo, e.getMessage(), line);
                }
            }
        }

        System.out.println("导入成功 = " + ok + "，跳过 = " + bad);
        System.out.println("输出文件前 3 行:");
        try (var lines = Files.lines(dst, StandardCharsets.UTF_8)) {
            lines.limit(3).forEach(System.out::println);
        }
    }

    /** 用 GBK 写一份带脏数据的源文件，模拟业务方导出的 Excel CSV。 */
    static void generate(Path p) throws Exception {
        Files.createDirectories(p.getParent());
        String content = """
                id,name,amount
                1,张三,100.50
                2,李四,200
                3,王五
                4,,50
                abc,赵六,10
                5,钱七,88.8
                """;
        Files.writeString(p, content, Charset.forName("GBK"));
    }
}
