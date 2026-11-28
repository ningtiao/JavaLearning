import java.io.BufferedReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * UTF-8 BOM：Windows 记事本常偷偷加上的 3 个字节 EF BB BF。
 * 它会被当成一个字符 U+FEFF 读进来，于是第一行“看起来一样但不 equals”。
 */
public class BomDemo {
    public static void main(String[] args) throws Exception {
        Path p = Paths.get("data", "bom.txt");
        Files.createDirectories(p.getParent());

        byte[] bom = {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF};
        byte[] text = "id,name\n1,张三\n".getBytes(StandardCharsets.UTF_8);
        byte[] all = new byte[bom.length + text.length];
        System.arraycopy(bom, 0, all, 0, bom.length);
        System.arraycopy(text, 0, all, bom.length, text.length);
        Files.write(p, all);

        System.out.println("文件前 6 字节: EF BB BF 69 64 2C");

        try (BufferedReader br = Files.newBufferedReader(p, StandardCharsets.UTF_8)) {
            String first = br.readLine();
            System.out.println("第一行内容      : \"" + first + "\"");
            System.out.println("长度            : " + first.length() + "（正常应为 7）");
            System.out.println("charAt(0)       : U+" + Integer.toHexString(first.charAt(0)).toUpperCase());
            System.out.println("equals(\"id,name\"): " + first.equals("id,name"));
            System.out.println("去掉 BOM 后     : " + first.replace("\uFEFF", ""));
        }

        // Files.readString 同样不会自动去 BOM
        String s = Files.readString(p, StandardCharsets.UTF_8);
        System.out.println("readString 开头是否 U+FEFF: " + (s.charAt(0) == '\uFEFF'));
    }
}
