import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.List;

/**
 * 换行符：\n（Unix）、\r\n（Windows）、\r（老 Mac）。
 * readLine() 三种都认，且不会把换行符带进结果；但自己 split("\\n") 就会留下 \r。
 */
public class LineEndingDemo {
    public static void main(String[] args) throws Exception {
        Path p = Paths.get("data", "lines.txt");
        Files.createDirectories(p.getParent());
        // 一行一种换行符，最后没有换行
        Files.writeString(p, "a\r\nb\rc\nd", StandardCharsets.UTF_8);

        System.out.println("原始字节: " + toHex(Files.readAllBytes(p)));

        try (BufferedReader br = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            String line;
            int i = 1;
            while ((line = br.readLine()) != null) {
                System.out.println("readLine #" + i++ + " = [" + escape(line) + "]");
            }
        }

        // 错误示范：按 \n 切
        String all = Files.readString(p, StandardCharsets.UTF_8);
        String[] parts = all.split("\n");
        System.out.println("\nsplit(\"\\\\n\") 结果:");
        for (int i = 0; i < parts.length; i++) {
            System.out.println("  #" + (i + 1) + " = [" + escape(parts[i]) + "] 长度=" + parts[i].length());
        }

        // 末尾换行不会多出一个空行，这一点容易误判
        Path p2 = Paths.get("data", "trailing.txt");
        Files.writeString(p2, "x\ny\n", StandardCharsets.UTF_8);
        List<String> lines = Files.readAllLines(p2, StandardCharsets.UTF_8);
        System.out.println("\n\"x\\ny\\n\" readAllLines -> " + lines.size() + " 行 " + lines);

        System.out.println("\nline.separator = " + System.lineSeparator().replace("\r", "\\r").replace("\n", "\\n"));
    }

    static String escape(String s) {
        return s.replace("\r", "\\r").replace("\n", "\\n");
    }

    static String toHex(byte[] bytes) {
        StringBuilder sb = new StringBuilder();
        for (byte b : bytes) {
            sb.append(String.format("%02X ", b));
        }
        return sb.toString().trim();
    }
}
