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
