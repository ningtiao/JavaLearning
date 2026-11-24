import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;
import java.util.random.RandomGenerator;

/**
 * 实战场景一：验证码、随机密码、邀请码、token。
 * <p>
 * 这是 Random 在业务里最高频的用途，也是最容易出安全问题的地方。
 */
public class VerifyCodeDemo {

    /** 安全随机源：实例要复用，线程安全 */
    private static final SecureRandom SECURE = new SecureRandom();

    public static void main(String[] args) {
        smsCode();
        imageCaptchaChars();
        randomPassword();
        inviteCode();
        apiToken();
        redPacket();
        summary();
    }

    // ------------------------------------------------------ 短信验证码
    private static void smsCode() {
        System.out.println("=== 1. 短信验证码（6 位数字） ===");

        System.out.println("最常见的三种写法：\n");

        System.out.println("写法 A  String.format(\"%06d\", random.nextInt(1000000))   <- 推荐");
        for (int i = 0; i < 5; i++) {
            System.out.println("    " + String.format("%06d", SECURE.nextInt(1_000_000)));
        }
        System.out.println("  关键是 %06d 补零。少了它，前导零会丢：");
        System.out.println("    nextInt(1000000) 可能产生 42，直接 toString 就变成 2 位验证码了");

        System.out.println("\n写法 B  100000 + nextInt(900000)                        也对，但范围少了");
        System.out.println("    它只能生成 100000~999999，排除了所有前导零的组合。");
        System.out.println("    可选空间从 100 万降到 90 万，而且攻击者知道首位不是 0。");

        System.out.println("\n写法 C  逐位拼接");
        StringBuilder sb = new StringBuilder(6);
        for (int i = 0; i < 6; i++) {
            sb.append(SECURE.nextInt(10));
        }
        System.out.println("    " + sb + "   （和写法 A 等价，但调用了 6 次随机）");

        System.out.println("\n安全性必须靠组合措施，不能只靠位数：");
        System.out.println("  6 位数字只有 100 万种，程序每秒能试几万次");
        System.out.println("  所以必须同时做到：");
        System.out.println("    1 用 SecureRandom（不能用 Random，否则能被预测）");
        System.out.println("    2 5 分钟过期");
        System.out.println("    3 同一手机号错 3~5 次就锁定");
        System.out.println("    4 同一手机号 60 秒内只能发一次（防短信轰炸和刷钱）");
        System.out.println("    5 验证成功或失败后立即删除，不允许复用");
        System.out.println("    6 比较时用常量时间比较");

        System.out.println("\n演示一个带状态的验证码服务（简化）：");
        CodeService service = new CodeService();
        String phone = "13800138000";
        String code = service.send(phone);
        System.out.println("  发给 " + phone + " 的验证码 : " + code);
        System.out.println("  用错误的码校验 : " + service.verify(phone, "000000"));
        System.out.println("  再错一次       : " + service.verify(phone, "111111"));
        System.out.println("  用正确的码     : " + service.verify(phone, code));
        System.out.println("  再用一次正确的 : " + service.verify(phone, code) + "   （已失效，不能复用）");
    }

    /** 极简验证码服务：演示「随机数 + 过期 + 次数限制 + 一次性」的组合 */
    static class CodeService {
        private record Entry(String code, long expireAt, int attempts) { }

        private final Map<String, Entry> store = new HashMap<>();
        private static final int MAX_ATTEMPTS = 3;
        private static final long TTL_MILLIS = 5 * 60 * 1000;

        String send(String phone) {
            String code = String.format("%06d", SECURE.nextInt(1_000_000));
            store.put(phone, new Entry(code, System.currentTimeMillis() + TTL_MILLIS, 0));
            return code;
        }

        String verify(String phone, String input) {
            Entry e = store.get(phone);
            if (e == null) {
                return "失败：验证码不存在或已使用";
            }
            if (System.currentTimeMillis() > e.expireAt()) {
                store.remove(phone);
                return "失败：已过期";
            }
            if (e.attempts() >= MAX_ATTEMPTS) {
                store.remove(phone);
                return "失败：尝试次数过多，已锁定";
            }
            // 常量时间比较，避免时序泄露
            boolean ok = java.security.MessageDigest.isEqual(
                    e.code().getBytes(), input.getBytes());
            if (ok) {
                store.remove(phone);                 // 一次性
                return "成功";
            }
            store.put(phone, new Entry(e.code(), e.expireAt(), e.attempts() + 1));
            return "失败：验证码错误（剩余 " + (MAX_ATTEMPTS - e.attempts() - 1) + " 次）";
        }
    }

    // ------------------------------------------------------ 图形验证码
    private static void imageCaptchaChars() {
        System.out.println("\n=== 2. 图形验证码的字符集设计 ===");

        System.out.println("直接用全部字母数字会有大问题：");
        System.out.println("  0 和 O、1 和 l 和 I、2 和 Z、5 和 S、8 和 B 在图片里分不清");
        System.out.println("  用户输错率飙升，客服工单也跟着来");
        System.out.println();
        System.out.println("所以要剔除易混淆字符：");
        System.out.println("  全集      : " + FULL_CHARS + "   (" + FULL_CHARS.length() + " 个)");
        System.out.println("  去混淆后  : " + SAFE_CHARS + "   (" + SAFE_CHARS.length() + " 个)");
        System.out.println("  去掉的数字: 0 1 2 5 8      （和 O o / l I i / Z z / S s / B b 混）");
        System.out.println("  去掉的大写: B I O S Z");
        System.out.println("  去掉的小写: b g i l o q s z  （g 和 9、q 和 9 在某些字体下很像）");
        System.out.println();

        System.out.println("生成 8 个 4 位验证码：");
        for (int i = 0; i < 8; i++) {
            System.out.println("  " + randomString(SAFE_CHARS, 4));
        }

        System.out.println("\n可选空间对比（4 位）：");
        System.out.printf("  全集   : %d^4 = %,d%n", FULL_CHARS.length(),
                (long) Math.pow(FULL_CHARS.length(), 4));
        System.out.printf("  去混淆 : %d^4 = %,d%n", SAFE_CHARS.length(),
                (long) Math.pow(SAFE_CHARS.length(), 4));
        System.out.println("  空间小了一些，但图形验证码本来就靠「人能认、机器难认」+ 一次性 + 限流，");
        System.out.println("  不靠穷举难度。可用性优先是对的。");

        System.out.println("\n顺便：图形验证码还会随机化干扰项");
        RandomGenerator rng = RandomGenerator.getDefault();
        System.out.println("  每个字符的旋转角度 : " + java.util.stream.IntStream.range(0, 4)
                .mapToObj(i -> String.format("%+.0f°", rng.nextDouble(-30, 30)))
                .toList());
        System.out.println("  字符的 Y 轴偏移     : " + java.util.stream.IntStream.range(0, 4)
                .mapToObj(i -> rng.nextInt(-5, 6) + "px")
                .toList());
        System.out.println("  干扰线的起止点     : (" + rng.nextInt(0, 120) + "," + rng.nextInt(0, 40)
                + ") -> (" + rng.nextInt(0, 120) + "," + rng.nextInt(0, 40) + ")");
        System.out.println("  这些纯展示效果用 ThreadLocalRandom 就行，不需要 SecureRandom。");
        System.out.println("  只有【验证码本身的内容】需要 SecureRandom。");
    }

    private static final String FULL_CHARS =
            "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz";
    private static final String SAFE_CHARS =
            "34679ACDEFGHJKLMNPQRTUVWXYacdefhjkmnprtuvwxy";

    private static String randomString(String charset, int length) {
        StringBuilder sb = new StringBuilder(length);
        for (int i = 0; i < length; i++) {
            sb.append(charset.charAt(SECURE.nextInt(charset.length())));
        }
        return sb.toString();
    }

    // ------------------------------------------------------ 随机密码
    private static void randomPassword() {
        System.out.println("\n=== 3. 随机密码：必须保证「每类字符至少一个」 ===");

        System.out.println("朴素写法的问题：从混合字符集里随机取 12 个");
        String mixed = "abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789!@#$%^&*";
        System.out.println("  " + randomString(mixed, 12));
        System.out.println("  " + randomString(mixed, 12));
        System.out.println("  问题：有一定概率完全不含特殊字符或数字，过不了密码强度校验。");

        System.out.println("\n实测 10 万次，有多少比例满足「四类字符都有」：");
        int ok = 0;
        for (int i = 0; i < 100_000; i++) {
            if (hasAllFourTypes(randomString(mixed, 12))) ok++;
        }
        System.out.printf("  %.2f%%  —— 也就是说约 %.2f%% 的密码会被强度校验打回%n",
                ok / 1000.0, 100 - ok / 1000.0);

        System.out.println("\n正确做法：每类先保证一个，剩下的随机填，最后整体洗牌");
        for (int i = 0; i < 5; i++) {
            String pwd = generateStrongPassword(12);
            System.out.println("  " + pwd + "   四类齐全：" + hasAllFourTypes(pwd));
        }

        System.out.println("\n最后那步洗牌不能省：");
        System.out.println("  如果直接拼成「小写+大写+数字+特殊+随机填充」，结构就固定了，");
        System.out.println("  攻击者知道第 1 位是小写、第 2 位是大写……有效搜索空间会缩小。");
        System.out.println();
        System.out.println("  没洗牌的样子（看前 4 位的规律）：");
        for (int i = 0; i < 3; i++) {
            System.out.println("    " + unshuffledPassword(12));
        }

        System.out.println("\n验证 10 万次强密码全部满足要求：");
        int allOk = 0;
        for (int i = 0; i < 100_000; i++) {
            if (hasAllFourTypes(generateStrongPassword(12))) allOk++;
        }
        System.out.println("  通过 " + allOk + " / 100000   100% 合规：" + (allOk == 100_000));
    }

    private static final String LOWER = "abcdefghijkmnpqrstuvwxyz";    // 去掉 l o
    private static final String UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";    // 去掉 I O
    private static final String DIGIT = "23456789";                    // 去掉 0 1
    private static final String SPECIAL = "!@#$%^&*-_=+";

    /** 生成强密码：每类至少一个 + 整体洗牌 */
    private static String generateStrongPassword(int length) {
        if (length < 4) {
            throw new IllegalArgumentException("长度至少 4，才能容纳四类字符");
        }
        char[] pwd = new char[length];
        // 1. 每类保证一个
        pwd[0] = LOWER.charAt(SECURE.nextInt(LOWER.length()));
        pwd[1] = UPPER.charAt(SECURE.nextInt(UPPER.length()));
        pwd[2] = DIGIT.charAt(SECURE.nextInt(DIGIT.length()));
        pwd[3] = SPECIAL.charAt(SECURE.nextInt(SPECIAL.length()));
        // 2. 其余从全集随机填
        String all = LOWER + UPPER + DIGIT + SPECIAL;
        for (int i = 4; i < length; i++) {
            pwd[i] = all.charAt(SECURE.nextInt(all.length()));
        }
        // 3. Fisher-Yates 洗牌，打散固定结构
        for (int i = length - 1; i > 0; i--) {
            int j = SECURE.nextInt(i + 1);
            char tmp = pwd[i];
            pwd[i] = pwd[j];
            pwd[j] = tmp;
        }
        return new String(pwd);
    }

    private static String unshuffledPassword(int length) {
        StringBuilder sb = new StringBuilder();
        sb.append(LOWER.charAt(SECURE.nextInt(LOWER.length())));
        sb.append(UPPER.charAt(SECURE.nextInt(UPPER.length())));
        sb.append(DIGIT.charAt(SECURE.nextInt(DIGIT.length())));
        sb.append(SPECIAL.charAt(SECURE.nextInt(SPECIAL.length())));
        String all = LOWER + UPPER + DIGIT + SPECIAL;
        while (sb.length() < length) {
            sb.append(all.charAt(SECURE.nextInt(all.length())));
        }
        return sb.toString();
    }

    private static boolean hasAllFourTypes(String s) {
        boolean lower = false, upper = false, digit = false, special = false;
        for (char c : s.toCharArray()) {
            if (Character.isLowerCase(c)) lower = true;
            else if (Character.isUpperCase(c)) upper = true;
            else if (Character.isDigit(c)) digit = true;
            else special = true;
        }
        return lower && upper && digit && special;
    }

    // ------------------------------------------------------ 邀请码
    private static void inviteCode() {
        System.out.println("\n=== 4. 邀请码 / 兑换码：要短、要好读、要防猜 ===");

        System.out.println("需求冲突：运营希望码短好念，安全希望码长难猜。");
        System.out.println("折中方案是「短码 + 服务端校验 + 使用次数限制」。\n");

        System.out.println("用 Crockford Base32 字符集（去掉 I L O U，防混淆也防脏词）：");
        System.out.println("  字符集 : " + BASE32 + "   (" + BASE32.length() + " 个)");
        System.out.println();
        System.out.println("8 位邀请码，分段展示更好读：");
        for (int i = 0; i < 6; i++) {
            String raw = randomString(BASE32, 8);
            System.out.println("  " + raw + "   ->   " + raw.substring(0, 4) + "-" + raw.substring(4));
        }

        System.out.printf("%n可选空间：%d^8 = %,.0f  约 %.1f 万亿%n",
                BASE32.length(), Math.pow(BASE32.length(), 8),
                Math.pow(BASE32.length(), 8) / 1e12);
        System.out.println("  发 100 万个码，命中率是 100 万 / 1.1 万亿 ≈ 百万分之一");
        System.out.println("  配上「猜错 10 次锁 IP」，暴力枚举就不可行了");

        System.out.println("\n加一位校验位，可以在不查库的情况下挡掉大部分手输错误：");
        for (int i = 0; i < 4; i++) {
            String body = randomString(BASE32, 7);
            String full = body + checkChar(body);
            System.out.println("  " + full + "   校验通过：" + isValid(full));
        }
        String broken = "ABCD";
        System.out.println("  手打错的码 \"" + broken + "EFGH\" 校验：" + isValid(broken + "EFGH"));
        System.out.println("  好处：用户输错时能立刻提示，不用打数据库，也减少了被枚举时的查询压力。");

        System.out.println("\n不要这么做：");
        System.out.println("  × 用自增 ID 做邀请码（能被遍历，还泄露业务量）");
        System.out.println("  × 用用户 ID + 时间戳拼（可预测）");
        System.out.println("  × 用 Random 而不是 SecureRandom（兑换码有金钱价值）");
        System.out.println("  × 发码时才生成随机数去查重，循环重试（高并发下会打满数据库）");
        System.out.println("    更好的办法：预生成一批码灌入库，发的时候直接取");
    }

    /** Crockford Base32：去掉了 I L O U */
    private static final String BASE32 = "0123456789ABCDEFGHJKMNPQRSTVWXYZ";

    private static char checkChar(String body) {
        int sum = 0;
        for (int i = 0; i < body.length(); i++) {
            sum += (i + 1) * BASE32.indexOf(body.charAt(i));
        }
        return BASE32.charAt(sum % BASE32.length());
    }

    private static boolean isValid(String code) {
        if (code == null || code.length() < 2) return false;
        String body = code.substring(0, code.length() - 1);
        for (char c : body.toCharArray()) {
            if (BASE32.indexOf(c) < 0) return false;
        }
        return checkChar(body) == code.charAt(code.length() - 1);
    }

    // ------------------------------------------------------ API token
    private static void apiToken() {
        System.out.println("\n=== 5. API Token / Session ID ===");
        System.out.println("这里不要自己拼字符，直接生成随机字节再编码。\n");

        for (int bits : new int[]{128, 256}) {
            byte[] buf = new byte[bits / 8];
            SECURE.nextBytes(buf);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
            System.out.println("  " + bits + " 位 -> " + token);
            System.out.println("       长度 " + token.length() + " 字符");
        }

        System.out.println("\n带前缀的 token（GitHub、Stripe 都这么做）：");
        for (int i = 0; i < 3; i++) {
            byte[] buf = new byte[24];
            SECURE.nextBytes(buf);
            System.out.println("  sk_live_" + Base64.getUrlEncoder().withoutPadding().encodeToString(buf));
        }
        System.out.println("  前缀的价值：");
        System.out.println("    1 一眼看出是什么类型的密钥（sk=secret key, pk=public key, live/test）");
        System.out.println("    2 可以写扫描规则，在 Git 提交、日志里自动发现泄露的密钥");
        System.out.println("    3 出问题时能快速定位是哪个系统的凭证");

        System.out.println("\n存储：数据库里不要存明文 token");
        byte[] raw = new byte[32];
        SECURE.nextBytes(raw);
        String plain = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
        System.out.println("  明文（只在创建时返回给用户一次）: " + plain);
        System.out.println("  入库存哈希                      : " + sha256Hex(plain));
        System.out.println("  校验时哈希输入再比对，库被拖也拿不到可用凭证。");
        System.out.println("  （token 本身是高熵随机，用 SHA-256 就够，不需要 bcrypt 那种慢哈希）");
    }

    private static String sha256Hex(String s) {
        try {
            var md = java.security.MessageDigest.getInstance("SHA-256");
            return java.util.HexFormat.of().formatHex(md.digest(s.getBytes()));
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    // ------------------------------------------------------ 随机红包
    private static void redPacket() {
        System.out.println("\n=== 6. 拼手气红包：随机金额但总额必须精确 ===");
        System.out.println("要求：n 个人分 total 分钱，每人至少 1 分，总和严格等于 total。\n");

        long total = 20000;   // 200 元
        int n = 10;

        System.out.println("算法一：二倍均值法（微信红包的经典做法）");
        long[] a = doubleAverage(total, n);
        printPacket(a, total);
        System.out.println("  每次抽取区间是 [1, 剩余金额/剩余人数 × 2]，");
        System.out.println("  这样期望值恒等于「剩余平均」，不会出现前面的人系统性拿得多。");

        System.out.println("\n算法二：切割法（随机选 n-1 个切点）");
        long[] b = cutPoints(total, n);
        printPacket(b, total);
        System.out.println("  一次算完，分布更「真随机」，但方差更大，容易出现 1 分和超大额并存。");

        System.out.println("\n两种算法的方差对比（各模拟 1 万次，200 元分 10 人）：");
        System.out.printf("  二倍均值法 最小 %4d 分   最大 %6d 分%n",
                minOver(10_000, () -> doubleAverage(total, n)),
                maxOver(10_000, () -> doubleAverage(total, n)));
        System.out.printf("  切割法     最小 %4d 分   最大 %6d 分%n",
                minOver(10_000, () -> cutPoints(total, n)),
                maxOver(10_000, () -> cutPoints(total, n)));
        System.out.println("  产品上通常选二倍均值法：体验更平滑，不会出现「99% 被一个人拿走」。");

        System.out.println("\n实现上的三个要点：");
        System.out.println("  1 全程用 long 存【分】，不要用 double。见 s02_math_traps/PrecisionDemo");
        System.out.println("  2 最后一个人直接拿剩余金额，而不是再摇一次 —— 这样总额必然精确");
        System.out.println("  3 红包有金钱价值，用 SecureRandom（防止有人算出大额在第几个）");

        System.out.println("\n验证总额守恒（1 万次，两种算法）：");
        boolean okA = true, okB = true;
        for (int i = 0; i < 10_000; i++) {
            okA &= java.util.Arrays.stream(doubleAverage(total, n)).sum() == total;
            okB &= java.util.Arrays.stream(cutPoints(total, n)).sum() == total;
        }
        System.out.println("  二倍均值法 总额始终正确 : " + okA);
        System.out.println("  切割法     总额始终正确 : " + okB);
    }

    /** 二倍均值法 */
    private static long[] doubleAverage(long total, int n) {
        long[] result = new long[n];
        long remain = total;
        for (int i = 0; i < n - 1; i++) {
            int remainPeople = n - i;
            // 区间 [1, remain/remainPeople * 2 - 1]，并保证后面每人至少 1 分
            long max = Math.max(1, remain / remainPeople * 2 - 1);
            max = Math.min(max, remain - (remainPeople - 1));
            long amount = 1 + SECURE.nextLong(max);
            result[i] = amount;
            remain -= amount;
        }
        result[n - 1] = remain;          // 最后一个人兜底，保证总额精确
        return result;
    }

    /** 切割法：在 [1, total-1] 里随机取 n-1 个不重复切点 */
    private static long[] cutPoints(long total, int n) {
        java.util.TreeSet<Long> cuts = new java.util.TreeSet<>();
        while (cuts.size() < n - 1) {
            cuts.add(1 + SECURE.nextLong(total - 1));
        }
        long[] result = new long[n];
        long prev = 0;
        int i = 0;
        for (long cut : cuts) {
            result[i++] = cut - prev;
            prev = cut;
        }
        result[n - 1] = total - prev;
        return result;
    }

    private static void printPacket(long[] amounts, long total) {
        StringBuilder sb = new StringBuilder("  ");
        long sum = 0;
        for (long a : amounts) {
            sb.append(String.format("%.2f  ", a / 100.0));
            sum += a;
        }
        System.out.println(sb);
        System.out.printf("  合计 %.2f 元，期望 %.2f 元，一致：%s%n",
                sum / 100.0, total / 100.0, sum == total);
    }

    private static long minOver(int rounds, java.util.function.Supplier<long[]> gen) {
        long min = Long.MAX_VALUE;
        for (int i = 0; i < rounds; i++) {
            for (long v : gen.get()) min = Math.min(min, v);
        }
        return min;
    }

    private static long maxOver(int rounds, java.util.function.Supplier<long[]> gen) {
        long max = Long.MIN_VALUE;
        for (int i = 0; i < rounds; i++) {
            for (long v : gen.get()) max = Math.max(max, v);
        }
        return max;
    }

    // ------------------------------------------------------------ 总结
    private static void summary() {
        System.out.println("\n=== 7. 本节要点 ===");
        System.out.println("  随机源选择   : 任何「猜中有好处」的码，一律 SecureRandom");
        System.out.println("  实例管理     : SecureRandom 放静态常量，复用，线程安全");
        System.out.println("  补零         : 数字码一定用 String.format(\"%0Nd\", ...)");
        System.out.println("  字符集       : 剔除易混淆字符，可用性优先于可选空间");
        System.out.println("  结构打散     : 按类拼出来的密码最后必须洗牌");
        System.out.println("  安全不靠长度 : 过期 + 限次 + 一次性 + 常量时间比较，缺一不可");
        System.out.println("  金额守恒     : long 存分 + 最后一个兜底，不要靠浮点凑");
        System.out.println("  存储         : token 入库存哈希，不存明文");
    }
}
