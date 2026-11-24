import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Random;

/**
 * SecureRandom：什么时候必须用、怎么用、和 Random 的性能差距。
 * <p>
 * 一句话判断标准：如果「别人能猜到这个数」会造成损失，就必须用 SecureRandom。
 */
public class SecureRandomDemo {

    public static void main(String[] args) throws Exception {
        whyRandomIsPredictable();
        basicUsage();
        algorithms();
        performance();
        tokenGeneration();
        checklist();
    }

    // ---------------------------------------------------- Random 可被预测
    private static void whyRandomIsPredictable() {
        System.out.println("=== 1. Random 的输出可以被反推 ===");
        System.out.println("Random 的状态只有 48 位，而 nextInt() 吐出高 32 位。");
        System.out.println("知道连续两个 nextInt()，穷举剩下的 16 位（最多 65536 次）就能定位状态。\n");

        Random victim = new Random();              // 种子未知
        int observed1 = victim.nextInt();
        int observed2 = victim.nextInt();
        System.out.println("  假设我们只截获到两个输出：" + observed1 + ", " + observed2);

        long cracked = crack(observed1, observed2);
        if (cracked >= 0) {
            System.out.println("  穷举 2^16 次后，破解出内部状态：" + cracked);
            Random clone = cloneFrom(cracked);
            System.out.println("\n  现在用破解出的状态预测接下来 5 个输出，并和真实值对比：");
            boolean allMatch = true;
            for (int i = 0; i < 5; i++) {
                int predicted = clone.nextInt();
                int actual = victim.nextInt();
                boolean ok = predicted == actual;
                allMatch &= ok;
                System.out.println("    预测 " + predicted + "   实际 " + actual + "   " + (ok ? "命中" : "未命中"));
            }
            System.out.println("  全部命中：" + allMatch);
        } else {
            System.out.println("  （本次未破解成功，重跑一次即可）");
        }

        System.out.println("\n这意味着什么：");
        System.out.println("  如果你的「找回密码链接」「短信验证码」「支付随机校验码」用 Random 生成，");
        System.out.println("  攻击者只要看到自己账号上的几个值，就能算出别人账号的值。");
        System.out.println("  破解成本就是上面这几行代码、几毫秒。");
    }

    private static final long MULTIPLIER = 0x5DEECE66DL;
    private static final long ADDEND = 0xBL;
    private static final long MASK = (1L << 48) - 1;

    /** 已知连续两个 nextInt()，穷举低 16 位还原内部状态 */
    private static long crack(int out1, int out2) {
        long high = ((long) out1) << 16;           // nextInt 返回的是状态的高 32 位
        for (int low = 0; low < (1 << 16); low++) {
            long candidate = (high | low) & MASK;
            long next = (candidate * MULTIPLIER + ADDEND) & MASK;
            if ((int) (next >>> 16) == out2) {
                return next;                       // 返回「已产出 out2」之后的状态
            }
        }
        return -1;
    }

    /** 用已知的内部状态造一个同步的 Random */
    private static Random cloneFrom(long internalState) {
        // Random 的构造函数会做 (seed ^ MULTIPLIER) & MASK，这里反过来抵消掉
        return new Random((internalState ^ MULTIPLIER) & MASK);
    }

    // ------------------------------------------------------------ 基本用法
    private static void basicUsage() {
        System.out.println("\n=== 2. 基本用法：它就是 Random 的子类 ===");
        SecureRandom sr = new SecureRandom();
        System.out.println("  SecureRandom extends Random ? "
                + Random.class.isAssignableFrom(SecureRandom.class));
        System.out.println("  所以 nextInt / nextDouble / nextBoolean / ints 全都能用：");
        System.out.println("    nextInt(100)   = " + sr.nextInt(100));
        System.out.println("    nextDouble()   = " + sr.nextDouble());
        System.out.println("    nextBoolean()  = " + sr.nextBoolean());
        System.out.println("    ints(5, 0, 10) = " + Arrays.toString(sr.ints(5, 0, 10).toArray()));

        System.out.println("\n最常用的是 nextBytes，生成原始随机字节：");
        byte[] bytes = new byte[16];
        sr.nextBytes(bytes);
        System.out.println("    16 字节（hex）: " + HexFormat.of().formatHex(bytes));
        System.out.println("    16 字节（Base64 URL）: "
                + Base64.getUrlEncoder().withoutPadding().encodeToString(bytes));

        System.out.println("\n三个使用注意：");
        System.out.println("  1 实例要复用（它是线程安全的，可以放静态常量）");
        System.out.println("     private static final SecureRandom SECURE_RANDOM = new SecureRandom();");
        System.out.println("  2 不要调 setSeed 去「加强」它 —— 自己提供的种子通常更差");
        System.out.println("     setSeed 是【追加】熵而不是替换（对默认实现而言），但也没必要调");
        System.out.println("  3 不要用 new SecureRandom(byte[] seed) 做可复现测试，");
        System.out.println("     那等于把安全性丢了。测试要可复现就注入一个普通 Random。");
    }

    // ------------------------------------------------------------ 算法选择
    private static void algorithms() throws NoSuchAlgorithmException {
        System.out.println("\n=== 3. 算法与熵源 ===");
        SecureRandom def = new SecureRandom();
        System.out.println("  默认实例的算法 : " + def.getAlgorithm());
        System.out.println("  Provider      : " + def.getProvider().getName());

        System.out.println("\n本机可用的 SecureRandom 算法：");
        java.security.Security.getProviders();
        Arrays.stream(java.security.Security.getProviders())
                .flatMap(p -> p.getServices().stream())
                .filter(s -> "SecureRandom".equals(s.getType()))
                .map(s -> "    " + s.getAlgorithm() + "   (" + s.getProvider().getName() + ")")
                .distinct()
                .sorted()
                .forEach(System.out::println);

        System.out.println("\n关于 NativePRNG / NativePRNGBlocking 和 Linux 上的阻塞问题：");
        System.out.println("  历史上 SecureRandom 在 Linux 服务器上会读 /dev/random，");
        System.out.println("  熵池不足时【阻塞】，导致应用启动卡住几十秒（经典的 Tomcat 启动慢）。");
        System.out.println("  缓解办法曾经是 -Djava.security.egd=file:/dev/./urandom");
        System.out.println("  现代 Linux（5.6+ 内核）getrandom() 不再长时间阻塞，这个问题基本消失了。");

        System.out.println("\n推荐写法：用 getInstanceStrong() 获取「平台认为最强」的实例");
        SecureRandom strong = SecureRandom.getInstanceStrong();
        System.out.println("  getInstanceStrong() 的算法 : " + strong.getAlgorithm());
        System.out.println("  它由 java.security 里的 securerandom.strongAlgorithms 配置决定。");
        System.out.println("  用途：生成长期密钥。普通的 token / 验证码用 new SecureRandom() 就够，");
        System.out.println("  因为 getInstanceStrong 在某些平台上可能阻塞。");
    }

    // ------------------------------------------------------------ 性能
    private static void performance() {
        System.out.println("\n=== 4. 性能：慢多少，以及要不要在意 ===");
        int n = 2_000_000;

        Random plain = new Random();
        SecureRandom secure = new SecureRandom();

        long t1 = timeIt(n, plain);
        long t2 = timeIt(n, secure);

        System.out.println("  各生成 " + n + " 个 nextInt(1000)：");
        System.out.println("    Random        : " + t1 + " ms");
        System.out.println("    SecureRandom  : " + t2 + " ms");
        System.out.printf("    慢约 %.1f 倍%n", t1 == 0 ? (double) t2 : (double) t2 / t1);
        System.out.println("  （具体倍数跟机器和算法有关，量级上大致是几倍到十几倍）");

        System.out.println("\n换个角度看这个数字：");
        double perCall = t2 * 1_000_000.0 / n;
        System.out.printf("  SecureRandom 每次调用约 %.0f 纳秒%n", perCall);
        System.out.println("  一个 HTTP 请求通常要几毫秒（几百万纳秒）。");
        System.out.println("  生成 32 字节 token 的开销在整个请求里完全可以忽略。");
        System.out.println();
        System.out.println("所以：");
        System.out.println("  安全相关的场景 -> 直接用 SecureRandom，性能不是理由");
        System.out.println("  真正的热路径（每秒上千万次的模拟、采样）-> ThreadLocalRandom");
    }

    private static long timeIt(int n, Random r) {
        for (int i = 0; i < 100_000; i++) r.nextInt(1000);     // 预热
        long start = System.nanoTime();
        long sink = 0;
        for (int i = 0; i < n; i++) {
            sink += r.nextInt(1000);
        }
        if (sink < 0) System.out.print("");
        return (System.nanoTime() - start) / 1_000_000;
    }

    // ---------------------------------------------------------- token 生成
    private static void tokenGeneration() {
        System.out.println("\n=== 5. 生成 token 的正确姿势 ===");
        SecureRandom sr = new SecureRandom();

        System.out.println("错误写法 1：拼 UUID 去掉横线当 token");
        System.out.println("  " + java.util.UUID.randomUUID().toString().replace("-", ""));
        System.out.println("  其实可以用，UUID.randomUUID() 内部就是 SecureRandom，有 122 位随机。");
        System.out.println("  但它固定 32 个 hex 字符，长度不可调，而且带版本位，不如直接生成字节。");

        System.out.println("\n错误写法 2：用字符表 + nextInt 拼，但字符表太小");
        System.out.println("  6 位纯数字 token：只有 10^6 = 100 万种，暴力枚举几秒钟的事");
        System.out.println("  这种长度只能用在「短信验证码 + 限流 + 5 分钟过期 + 错 3 次锁定」的组合里");

        System.out.println("\n推荐写法：直接生成足够的随机字节，再 Base64 URL 编码");
        for (int bytes : new int[]{16, 32}) {
            byte[] buf = new byte[bytes];
            sr.nextBytes(buf);
            String token = Base64.getUrlEncoder().withoutPadding().encodeToString(buf);
            System.out.println("  " + bytes + " 字节 = " + bytes * 8 + " 位随机 -> 长度 "
                    + token.length() + " 的 token");
            System.out.println("    " + token);
        }
        System.out.println();
        System.out.println("  用 URL 安全的编码器（getUrlEncoder），普通 Base64 的 + / = 在 URL 和 Cookie 里会出问题。");
        System.out.println("  withoutPadding() 去掉末尾的 =，更干净。");

        System.out.println("\n位数怎么选：");
        System.out.println("  128 位（16 字节）：会话 token、API Key、重置密码链接，业界下限");
        System.out.println("  256 位（32 字节）：长期凭证、加密密钥");
        System.out.println("  低于 128 位要配合过期时间和失败次数限制");

        System.out.println("\n验证 token 时用常量时间比较，避免时序攻击：");
        byte[] a = "secret-token-value".getBytes();
        byte[] b = "secret-token-value".getBytes();
        byte[] c = "secret-token-valuX".getBytes();
        System.out.println("  MessageDigest.isEqual(a, b) = " + java.security.MessageDigest.isEqual(a, b));
        System.out.println("  MessageDigest.isEqual(a, c) = " + java.security.MessageDigest.isEqual(a, c));
        System.out.println("  别用 String.equals —— 它发现第一个不同字符就返回，");
        System.out.println("  耗时会泄露「前几位猜对了」的信息。");
    }

    // ------------------------------------------------------------ 清单
    private static void checklist() {
        System.out.println("\n=== 6. 必须用 SecureRandom 的清单 ===");
        System.out.println("  会话 ID / Session Token / JWT 的 jti");
        System.out.println("  密码重置链接、邮箱验证链接里的随机串");
        System.out.println("  短信/邮件验证码");
        System.out.println("  API Key、Access Token、Refresh Token");
        System.out.println("  加密密钥、IV、nonce、salt");
        System.out.println("  CSRF token");
        System.out.println("  抽奖、红包这类「中奖结果有金钱价值」的场景");
        System.out.println("  任何「猜中了有好处」的随机数");
        System.out.println();
        System.out.println("可以用普通 Random / ThreadLocalRandom 的：");
        System.out.println("  负载均衡选节点、重试退避抖动");
        System.out.println("  缓存过期时间打散、灰度分流");
        System.out.println("  洗牌、采样、压测数据、蒙特卡洛模拟");
        System.out.println("  游戏内无经济价值的随机表现");
        System.out.println();
        System.out.println("判断不了的时候，就用 SecureRandom。多花的几百纳秒买不来任何麻烦。");
    }
}
