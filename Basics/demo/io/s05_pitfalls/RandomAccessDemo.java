import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * RandomAccessFile：既能读又能写，还能任意定位。
 * 适合：读文件尾部、二进制格式解析、断点续传；不适合：当普通文本读取用。
 */
public class RandomAccessDemo {
    public static void main(String[] args) throws Exception {
        Path p = Paths.get("data", "raf.txt");
        Files.createDirectories(p.getParent());
        Files.writeString(p, "0123456789ABCDEF", StandardCharsets.UTF_8);

        try (RandomAccessFile raf = new RandomAccessFile(p.toFile(), "r")) {
            System.out.println("length = " + raf.length());

            raf.seek(10);
            byte[] buf = new byte[4];
            raf.readFully(buf);   // readFully：读不满就抛 EOFException
            System.out.println("seek(10) 读 4 字节 = " + new String(buf, StandardCharsets.UTF_8));

            raf.seek(raf.length() - 3);
            byte[] tail = new byte[3];
            raf.readFully(tail);
            System.out.println("读最后 3 字节 = " + new String(tail, StandardCharsets.UTF_8));

            System.out.println("当前指针 = " + raf.getFilePointer());
        }

        // 读写模式：覆盖中间两个字节
        try (RandomAccessFile raf = new RandomAccessFile(p.toFile(), "rw")) {
            raf.seek(2);
            raf.write("XY".getBytes(StandardCharsets.UTF_8));
        }
        System.out.println("改写后 = " + Files.readString(p, StandardCharsets.UTF_8));
    }
}
