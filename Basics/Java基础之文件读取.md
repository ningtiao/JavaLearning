# Java 基础之文件读取

> 只讲日常真正会用到的部分。输出均在 **JDK 21.0.11 / macOS** 实测。
> 一句话：**文本用 `Files.readString` / `Files.lines`，大文件用 `BufferedReader`，二进制用 `InputStream`，编码永远显式写。**
> 配套可运行代码：[`demo/io/`](demo/io/README.md)；第 7 节是三个完整实战代码，可直接运行。

https://zhuanlan.zhihu.com/p/339834622

---

## 1. 先分清：字节流还是字符流

| | 字节流 | 字符流 |
|---|---|---|
| 基类 | `InputStream` / `OutputStream` | `Reader` / `Writer` |
| 单位 | 字节（8 bit） | 字符（char，UTF-16 码元） |
| 适合 | 图片、zip、pdf、class 文件 | txt、csv、json、xml、日志 |
| 常用实现 | `FileInputStream`、`BufferedInputStream` | `FileReader`、`InputStreamReader`、`BufferedReader` |

记法：**字符流 = 字节流 + 编码解码**。字符流底层还是读字节，只是帮你把字节按字符集翻译成 `char`。

---

## 2. 四种常用读法

> 下面的片段省略了 import，重点看 API 用法；完整可运行的类在第 7 节。

### 2.1 小文本文件：一次读完

```java
Path path = Path.of("data/hello.txt");

String text = Files.readString(path, StandardCharsets.UTF_8);        // JDK 11+
List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8); // JDK 7+
```

适合几 MB 以内的配置文件、模板、小 JSON。**别拿它读几个 G 的日志**，会 `OutOfMemoryError`。

### 2.2 大文本文件：逐行流式（最常用）

```java
try (BufferedReader br = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
    String line;
    while ((line = br.readLine()) != null) {   // null 才是结束，不是 ""
        System.out.println(line);
    }
}
```

或者用 Stream，写法更短，但**必须关闭**（`Files.lines` 持有文件句柄）：

```java
try (Stream<String> lines = Files.lines(path, StandardCharsets.UTF_8)) {
    long errors = lines.filter(l -> l.contains("ERROR")).count();
}
```

### 2.3 二进制文件：InputStream + 缓冲区

```java
try (InputStream in = new FileInputStream("data/logo.png")) {
    byte[] buf = new byte[8192];
    int n;
    while ((n = in.read(buf)) != -1) {   // n 是本次读到的字节数
        // 处理 buf[0..n-1]
    }
}
```

写文件同理，`out.write(buf, 0, n)`，第三个参数别丢。

### 2.4 只读文件的一小段：RandomAccessFile

```java
try (RandomAccessFile raf = new RandomAccessFile("data/app.log", "r")) {
    raf.seek(raf.length() - 1024);   // 跳到末尾前 1KB
    byte[] tail = new byte[1024];
    raf.readFully(tail);             // 读不满会抛 EOFException
}
```

适合读日志尾部、解析固定长度的二进制格式。

---

## 3. 编码：乱码只有两个原因

1. **写和读用的字符集不一致**；
2. **用了平台默认编码** —— 换台机器（Windows GBK / Linux UTF-8）就乱。

所以：**每个 API 都显式传 `StandardCharsets.UTF_8`**。

| 想用的类 | 错误写法（默认编码） | 正确写法 |
|---|---|---|
| `FileReader` | `new FileReader(f)` | `new InputStreamReader(new FileInputStream(f), UTF_8)` |
| `FileWriter` | `new FileWriter(f)` | `new OutputStreamWriter(new FileOutputStream(f), UTF_8)` |
| `Scanner` | `new Scanner(f)` | `new Scanner(f, UTF_8)` |
| `PrintWriter` | `new PrintWriter(f)` | `new PrintWriter(f, UTF_8)`（JDK 10+） |
| `Files` | `readString(p)`（默认已是 UTF-8，但建议显式） | `Files.readString(p, UTF_8)` |

> JDK 18 起默认编码统一为 UTF-8（JEP 400），但显式写出来仍然是最稳的习惯。

### BOM 坑

Windows 上有些工具（Excel 导出的 CSV、旧版记事本）会在 UTF-8 文件开头加 `EF BB BF` 三个字节，它会被读成一个字符 `U+FEFF`：

```java
String first = br.readLine();
first.length();              // 比看到的长度多 1
first.equals("id,name");     // false
first.startsWith("\uFEFF");  // true
```

处理：读第一行后去掉 `\uFEFF`。`Files.readString` 不会自动帮你处理。

---

## 4. 六个必踩的坑

**① `read()` 返回 `int`，不是 `byte`**

范围 0~255，EOF 返回 `-1`。用 `byte` 接收时，字节 `0xFF` 会变成 `-1`，被误判成文件结束，导致数据被截断。

**② `read(byte[])` 返回的是"读了多少个"**

不是数组长度。最后一次通常读不满：

```java
byte[] buf = new byte[4096];
int n = in.read(buf);
new String(buf, 0, n, UTF_8);   // 不能 new String(buf)
```

**③ `readLine()` 会吃掉换行符，但三种换行都认**

`\n`、`\r\n`、`\r` 都当行结束，返回的字符串里不含换行符。自己 `split("\n")` 时，Windows 文件的每行末尾会残留 `\r`，导致 `"abc".equals(line)` 为 false。

**④ 流必须关闭，用 try-with-resources**

```java
try (BufferedReader br = Files.newBufferedReader(path, UTF_8)) {
    ...
}
```

关闭顺序与声明相反；`close()` 抛的异常会作为 suppressed 挂在主异常上。包装流（`BufferedReader`）关闭时会连带关闭底层流，不要重复关。

**⑤ `available()` 不是文件大小**

它只表示"能立刻无阻塞读到的字节数"，网络流上尤其不可靠。**判断结束只认 `read() == -1`**。

**⑥ 文件不存在、是目录、没权限，抛的异常不一样**

`NoSuchFileException`、`FileSystemException`、`AccessDeniedException`，都是 `IOException` 的子类。别只 catch `FileNotFoundException`。

---

## 5. 性能：缓冲是数量级差异

读 11 MB 文本（单次运行，看量级）：

| 方式 | 耗时 |
|---|---|
| `FileInputStream` 单字节 `read()` | **10842 ms** |
| `BufferedInputStream` 单字节 | 174 ms |
| `BufferedReader.readLine()` | 97 ms |
| `Scanner.nextLine()` | 361 ms |
| `Files.readString()` | 33 ms |
| `Files.readAllBytes()` | 3 ms |
| `FileChannel` + `ByteBuffer` | 4 ms |

拷贝 4 MB 文件：

| 方式 | 耗时 |
|---|---|
| 逐字节，两端都不缓冲 | 19963 ms |
| 只缓冲输入，输出仍逐字节 | 13755 ms |
| 两端都缓冲 | 185 ms |
| 自己用 `byte[8192]` | **7 ms** |

结论：
- **永远别写单字节 `read()`/`write()` 循环**，一次系统调用读一个字节；
- 缓冲读 + 缓冲写要成对，只包一端仍然慢；
- 文本处理优先 `BufferedReader` / `Files.lines`，它们按块读、按行切；
- `Scanner` 胜在好用（`nextInt`、分隔符），纯逐行读比 `BufferedReader` 慢几倍。

---

## 6. 选型速查

| 场景 | 用什么 |
|---|---|
| 小文本文件整个读进来 | `Files.readString` |
| 按行读、文件不大 | `Files.readAllLines` |
| 大文件逐行处理 | `BufferedReader` 或 `Files.lines` |
| 二进制 / 图片 / 压缩包 | `InputStream` + `byte[]` |
| 从 jar / classpath 读 | `getResourceAsStream("/config.yml")` |
| 读文件尾部、定点读写 | `RandomAccessFile` |
| 超大文件、追求吞吐 | `FileChannel` + `ByteBuffer`（或 `transferTo`） |

---

## 7. 三个实战场景（完整可运行）

> 下面三个类都是完整源码（含 import），不依赖第三方库。
> 存成同名 `.java` 后直接运行：`java -Dfile.encoding=UTF-8 Xxx.java`（JDK 11+ 支持单文件启动）。
> `ConfigDemo` 需要 classpath 里的默认配置，运行命令见该节。

### 7.1 场景一：启动时加载配置

打包成 jar 后不能改里面的配置，所以常见做法是：**classpath 里放默认值，外部同名文件覆盖，必填项启动时校验**。

```java
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * 场景一：启动时加载配置。
 *
 * 规则（和 Spring Boot 的思路一致）：
 * 1. 先读 classpath 里的 /app.properties，作为打包进 jar 的默认值；
 * 2. 再用外部配置文件（本例是 data/app.properties）覆盖，改配置不用重新打包；
 * 3. 必填项缺失时直接抛异常，在启动阶段失败，而不是运行到一半才 NPE。
 */
public class ConfigDemo {
    private final Map<String, String> values = new LinkedHashMap<>();

    public static ConfigDemo load(Path external) throws IOException {
        ConfigDemo cfg = new ConfigDemo();

        // 1) classpath：打成 jar 后依然能读到
        try (InputStream in = ConfigDemo.class.getResourceAsStream("/app.properties")) {
            if (in != null) {
                cfg.parse(new BufferedReader(new InputStreamReader(in, StandardCharsets.UTF_8)));
            }
        }

        // 2) 外部文件覆盖：文件不存在就跳过，不报错
        if (external != null && Files.isRegularFile(external)) {
            try (BufferedReader br = Files.newBufferedReader(external, StandardCharsets.UTF_8)) {
                cfg.parse(br);
            }
        }
        return cfg;
    }

    private void parse(BufferedReader br) throws IOException {
        String line;
        while ((line = br.readLine()) != null) {
            line = line.strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            int eq = line.indexOf('=');
            if (eq <= 0) {
                continue;   // 没有等号，忽略
            }
            values.put(line.substring(0, eq).strip(), line.substring(eq + 1).strip());
        }
    }

    public String get(String key, String defaultValue) {
        return values.getOrDefault(key, defaultValue);
    }

    public String require(String key) {
        String v = values.get(key);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException("缺少必填配置: " + key);
        }
        return v;
    }

    public static void main(String[] args) throws Exception {
        Path p = Path.of("data", "app.properties");
        Files.createDirectories(p.getParent());
        Files.writeString(p, """
                # 数据库配置（等号两侧的空格会被去掉）
                db.url = jdbc:mysql://localhost:3306/demo
                db.user = root
                db.poolSize = 8
                """, StandardCharsets.UTF_8);

        ConfigDemo cfg = ConfigDemo.load(p);
        System.out.println("app.name    = " + cfg.get("app.name", "未命名"));
        System.out.println("db.url      = " + cfg.require("db.url"));
        System.out.println("db.user     = " + cfg.require("db.user"));
        System.out.println("db.poolSize = " + cfg.get("db.poolSize", "4") + "（classpath 默认 4，被外部文件覆盖）");
        System.out.println("db.password = " + cfg.get("db.password", "未配置"));

        try {
            cfg.require("db.password");
        } catch (IllegalStateException e) {
            System.out.println("启动失败: " + e.getMessage());
        }
    }
}
```

要点：
- `getResourceAsStream("/app.properties")` 从 classpath 读，打成 jar 后依然有效；资源不存在返回 `null`，不是抛异常。
- 先解析默认值、再解析外部文件，后写的覆盖先写的，优先级自然实现。
- `require()` 在启动阶段失败，比运行到一半才 NPE 好排查。
- `parse()` 处理了注释、空行、等号两侧空格；`indexOf('=')` 只切第一个等号，值里可以再出现 `=`。

运行：

```bash
java -cp resources -Dfile.encoding=UTF-8 ConfigDemo.java
```

```text
app.name    = 用户中心服务
db.url      = jdbc:mysql://localhost:3306/demo
db.user     = root
db.poolSize = 8（classpath 默认 4，被外部文件覆盖）
db.password = 未配置
启动失败: 缺少必填配置: db.password
```

### 7.2 场景二：大日志文件统计

线上日志动辄几百 MB，`Files.readAllLines` 会直接 OOM。正确做法是**只读一遍，内存里只留聚合结果**。

```java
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
```

要点：
- 内存占用只跟“级别数、小时数、不同错误消息数”有关，跟文件大小无关。
- `split("\\s+", 4)` 限制 4 段，错误消息里的空格不会被切碎。
- 坏行计数后跳过，不中断整批；日志分析要容错，不能一行脏数据就全盘失败。
- 示例用 `substring(0, 2)` 取小时；真实项目建议 `LocalDateTime.parse` 配 `DateTimeFormatter`。

运行 5 万行（其中 1% 是故意写坏的）：

```text
文件 = 1770 KB，总行数 = 50000，格式错误 = 504
级别统计 = {DEBUG=8151, ERROR=8345, INFO=24604, WARN=8396}
按小时分布 = {08=4970, 09=4990, 10=4844, 11=5008, 12=4931, 13=4973, 14=4934, 15=4936, 16=4921, 17=4989}
Top 3 错误:
  db timeout   4173 次
  null pointer 2087 次
  disk full    2085 次
```

### 7.3 场景三：GBK 的 CSV 清洗成 UTF-8

业务方从 Excel 导出的 CSV 常是 GBK，直接按 UTF-8 读就是乱码。导入前先做一次编码转换和字段校验。

```java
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
```

要点：
- 读用 `Charset.forName("GBK")`，写用 `UTF_8`，编码在流的入口/出口一次性转掉，不要先读成 `String` 再转字节。
- 表头、空行、列数、数字格式、空 name 都校验；错误行带行号跳过，不中断整批导入。
- 金额用 `BigDecimal`，避免 `double` 精度问题；写回用 `toPlainString()` 防止科学计数法。
- 这个例子按逗号硬切，不处理引号内的逗号；生产请用 OpenCSV / commons-csv，本例只聚焦文件读取与编码。

运行结果：

```text
第 4 行跳过: 列数=2（3,王五）
第 5 行跳过: name 为空（4,,50）
第 6 行跳过: For input string: "abc"（abc,赵六,10）
导入成功 = 3，跳过 = 3
输出文件前 3 行:
id,name,amount
1,张三,100.50
2,李四,200
```

---

## 8. 小练习

1. 统计一个日志文件中 `ERROR` 出现的次数，要求内存占用与文件大小无关。
2. 把 GBK 编码的 CSV 转成 UTF-8，逐行读写，不要一次加载。
3. 写一个 `tail -n 10`：只输出文件最后 10 行（提示：从文件末尾按块回读）。

---

## 9. 一页速查

```java
// 读全部文本
String s = Files.readString(path, StandardCharsets.UTF_8);

// 读所有行
List<String> lines = Files.readAllLines(path, StandardCharsets.UTF_8);

// 逐行（大文件）
try (BufferedReader br = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
    String line;
    while ((line = br.readLine()) != null) { /* ... */ }
}

// 字节
try (InputStream in = Files.newInputStream(path)) {
    byte[] buf = new byte[8192];
    int n;
    while ((n = in.read(buf)) != -1) { /* buf[0..n-1] */ }
}

// 从 classpath
try (InputStream in = Main.class.getResourceAsStream("/config.properties")) { /* ... */ }
```

> 记住三件事：**显式 UTF-8、用缓冲、只认 `-1` 判结束。**
