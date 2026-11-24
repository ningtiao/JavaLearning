import java.util.HashMap;
import java.util.Map;

/**
 * Math 的整数陷阱：abs 溢出、静默溢出、负数取模、负 hash 分桶。
 * <p>
 * 这一组坑的共同特点是：代码能编译、能运行、不报错，只是算错了。
 */
public class OverflowDemo {

    public static void main(String[] args) {
        absMinValue();
        silentOverflow();
        exactMethods();
        negativeModulo();
        hashBucketTrap();
        midpointOverflow();
        checklist();
    }

    // ------------------------------------------------- abs(MIN_VALUE) 的坑
    private static void absMinValue() {
        System.out.println("=== 1. Math.abs 可能返回负数 ===");
        System.out.println("  Integer.MIN_VALUE      = " + Integer.MIN_VALUE);
        System.out.println("  Math.abs(MIN_VALUE)    = " + Math.abs(Integer.MIN_VALUE) + "   <- 还是负的！");
        System.out.println("  结果 >= 0 吗？ " + (Math.abs(Integer.MIN_VALUE) >= 0));
        System.out.println();
        System.out.println("原因：int 的范围是 -2147483648 ~ 2147483647，不对称。");
        System.out.println("     +2147483648 根本表示不出来，取反后溢出又绕回了自己。");
        System.out.println("     Long.MIN_VALUE 同理：Math.abs(" + Long.MIN_VALUE + ") = "
                + Math.abs(Long.MIN_VALUE));
        System.out.println();
        System.out.println("JDK 的文档明确写了这个行为，不是 bug。所以 abs 的结果不能假设非负。");

        System.out.println("\nJDK 15 起有了会报错的版本 Math.absExact：");
        try {
            Math.absExact(Integer.MIN_VALUE);
        } catch (ArithmeticException e) {
            System.out.println("  Math.absExact(Integer.MIN_VALUE) -> ArithmeticException: " + e.getMessage());
        }
        System.out.println("  Math.absExact(-10) = " + Math.absExact(-10) + "   （正常值不受影响）");
    }

    // ---------------------------------------------------------- 静默溢出
    private static void silentOverflow() {
        System.out.println("\n=== 2. 整数运算溢出不报错，直接给错值 ===");
        int max = Integer.MAX_VALUE;
        System.out.println("  Integer.MAX_VALUE     = " + max);
        System.out.println("  MAX_VALUE + 1         = " + (max + 1) + "   （绕回最小值）");
        System.out.println("  MAX_VALUE * 2         = " + (max * 2));

        System.out.println("\n一个很典型的业务 bug：算毫秒数");
        int days = 30;
        System.out.println("  int  : 30 * 24 * 60 * 60 * 1000 = " + (days * 24 * 60 * 60 * 1000) + "   <- 负数！");
        System.out.println("  long : 30L * 24 * 60 * 60 * 1000 = " + (30L * 24 * 60 * 60 * 1000));
        System.out.println("  坑在于：赋给 long 的变量也救不了，因为右边先按 int 算完才转换");
        long wrong = days * 24 * 60 * 60 * 1000;
        System.out.println("    long wrong = 30 * 24 * 60 * 60 * 1000; -> " + wrong);
        System.out.println("  必须让【第一个】操作数就是 long，或者用 TimeUnit：");
        System.out.println("    TimeUnit.DAYS.toMillis(30) = " + java.util.concurrent.TimeUnit.DAYS.toMillis(30));

        System.out.println("\n浮点就不一样了，溢出会变成 Infinity 而不是绕回：");
        System.out.println("  Double.MAX_VALUE * 2 = " + (Double.MAX_VALUE * 2));
        System.out.println("  1.0 / 0              = " + (1.0 / 0) + "   （浮点除零不抛异常）");
        try {
            System.out.println(1 / 0);
        } catch (ArithmeticException e) {
            System.out.println("  1 / 0                -> ArithmeticException: " + e.getMessage() + "（整数除零才抛）");
        }
        System.out.println("  0.0 / 0              = " + (0.0 / 0));
    }

    // ------------------------------------------------------- xxxExact 系列
    private static void exactMethods() {
        System.out.println("\n=== 3. 用 xxxExact 系列把静默溢出变成异常 ===");
        System.out.println("Math 提供了一整套会抛 ArithmeticException 的版本：");
        System.out.println("  addExact, subtractExact, multiplyExact, negateExact,");
        System.out.println("  incrementExact, decrementExact, absExact, toIntExact, divideExact");
        System.out.println();

        System.out.println("  Math.addExact(1, 2) = " + Math.addExact(1, 2) + "   （正常情况跟 + 一样）");
        tryExact("Math.addExact(Integer.MAX_VALUE, 1)", () -> Math.addExact(Integer.MAX_VALUE, 1));
        tryExact("Math.multiplyExact(100000, 100000)", () -> Math.multiplyExact(100000, 100000));
        tryExact("Math.negateExact(Integer.MIN_VALUE)", () -> Math.negateExact(Integer.MIN_VALUE));
        tryExact("Math.toIntExact(3000000000L)", () -> Math.toIntExact(3_000_000_000L));
        tryExact("Math.divideExact(Integer.MIN_VALUE, -1)", () -> Math.divideExact(Integer.MIN_VALUE, -1));

        System.out.println("\n顺便看看那个容易被忽略的除法溢出：");
        System.out.println("  Integer.MIN_VALUE / -1 = " + (Integer.MIN_VALUE / -1) + "   <- 唯一会溢出的除法");

        System.out.println("\n还有 multiplyHigh / multiplyFull，处理大整数乘法：");
        System.out.println("  Math.multiplyFull(100000, 100000) = " + Math.multiplyFull(100_000, 100_000)
                + "   （两个 int 相乘得 long，不溢出）");

        System.out.println("\n什么时候该用 Exact 版：金额累加、库存扣减、计数器、ID 生成");
        System.out.println("——任何「算错了比报错更糟」的地方。");
    }

    private static void tryExact(String label, Runnable r) {
        try {
            r.run();
            System.out.println("  " + label + " -> 没抛异常");
        } catch (ArithmeticException e) {
            System.out.println("  " + label + " -> ArithmeticException: " + e.getMessage());
        }
    }

    // --------------------------------------------------------- 负数取模
    private static void negativeModulo() {
        System.out.println("\n=== 4. 负数的 / 和 % vs floorDiv 和 floorMod ===");
        System.out.printf("%-10s %-8s %-8s %-12s %-12s%n", "a, b", "a / b", "a % b", "floorDiv", "floorMod");
        System.out.println("-".repeat(54));
        int[][] cases = {{7, 3}, {-7, 3}, {7, -3}, {-7, -3}};
        for (int[] c : cases) {
            int a = c[0], b = c[1];
            System.out.printf("%-10s %-8s %-8s %-12s %-12s%n",
                    a + ", " + b, a / b, a % b, Math.floorDiv(a, b), Math.floorMod(a, b));
        }

        System.out.println("\n两套语义的区别：");
        System.out.println("  / 和 %   ：商向 0 截断，余数的符号跟【被除数】");
        System.out.println("  floorXxx ：商向 -∞ 取整，余数的符号跟【除数】，所以除数为正时余数一定非负");
        System.out.println();
        System.out.println("数学上的「模运算」是 floorMod 这一套。Python 的 % 就是 floorMod。");
        System.out.println("Java 的 % 严格说是「取余」(remainder) 而不是「取模」(modulo)。");

        System.out.println("\n什么时候必须用 floorMod：");
        System.out.println("  1 把任意整数映射到 [0, n) 的桶里（分片、哈希、环形数组下标）");
        System.out.println("  2 时间/角度的周期换算，比如「3 点往前推 5 小时」");
        int hour = Math.floorMod(3 - 5, 24);
        System.out.println("    Math.floorMod(3 - 5, 24) = " + hour + " 点     （(3-5) % 24 = " + ((3 - 5) % 24) + "，错）");
        System.out.println("  3 环形缓冲区回绕");
        int[] ring = {10, 20, 30, 40, 50};
        int idx = -2;
        System.out.println("    ring[Math.floorMod(-2, 5)] = " + ring[Math.floorMod(idx, ring.length)]
                + "   （倒数第二个元素）");
    }

    // ------------------------------------------------------- hash 分桶
    private static void hashBucketTrap() {
        System.out.println("\n=== 5. 实战：用 hashCode 分桶，abs % n 是错的 ===");

        int buckets = 3;
        System.out.println("场景：按 key 的 hashCode 把请求分到 " + buckets + " 个库/分片上\n");

        System.out.println("写法 A  Math.abs(hash) % n   —— 绝大多数时候对，极少数时候炸");
        System.out.println("写法 B  Math.floorMod(hash, n) —— 永远对");
        System.out.println();

        String evil = "polygenelubricants";   // 这个字符串的 hashCode 恰好是 Integer.MIN_VALUE
        System.out.println("  \"" + evil + "\".hashCode() = " + evil.hashCode());
        System.out.println("  它正好等于 Integer.MIN_VALUE ? " + (evil.hashCode() == Integer.MIN_VALUE));
        System.out.println();

        String[] keys = {"user:1001", "user:1002", "order:88", evil};
        for (String key : keys) {
            int h = key.hashCode();
            int a = Math.abs(h) % buckets;
            int b = Math.floorMod(h, buckets);
            String flag = (a == b && a >= 0) ? "" : "   <<< 不一致";
            System.out.printf("  %-20s hash=%-12d abs%%n=%-4d floorMod=%-4d%s%n", key, h, a, b, flag);
        }

        System.out.println("\n  最后一行 abs%n 给出了负下标 "
                + (Math.abs(evil.hashCode()) % buckets) + "，拿去访问数组就是 ArrayIndexOutOfBoundsException。");
        System.out.println("  推导：Math.abs(MIN_VALUE) 还是 MIN_VALUE（见第 1 节），负数 % 3 的结果也是负的。");
        System.out.println("  这种 bug 的特征：线上跑了半年没事，某天来了一个特定的 key 就崩，");
        System.out.println("  而且很难复现，因为需要 hashCode 恰好是 Integer.MIN_VALUE。");
        System.out.println();
        System.out.println("  补一个更阴的点：桶数如果恰好是 2 的幂，abs%n 反而不会暴露问题");
        System.out.println("    Math.abs(MIN_VALUE) % 4 = " + (Math.abs(Integer.MIN_VALUE) % 4)
                + "（MIN_VALUE 本身能被 4 整除，余数是 0，看起来正常）");
        System.out.println("    Math.abs(MIN_VALUE) % 3 = " + (Math.abs(Integer.MIN_VALUE) % 3) + "（这才露馅）");
        System.out.println("  所以「我们线上跑着没事」不能当成这个写法正确的证据。");

        System.out.println("\n另一种常见写法：hash & (n - 1)，但有前提");
        System.out.println("  只有 n 是 2 的幂时才等价于取模。HashMap 就是靠这个，所以它的容量总是 2 的幂。");
        for (int h : new int[]{-7, 7, Integer.MIN_VALUE}) {
            System.out.printf("  h=%-12d  h & 3 = %-4d floorMod(h, 4) = %-4d  h & 5 = %-4d floorMod(h, 6) = %d%n",
                    h, h & 3, Math.floorMod(h, 4), h & 5, Math.floorMod(h, 6));
        }
        System.out.println("  看最后两列：n = 6 时 & 5 和取模完全不是一回事。");

        System.out.println("\n顺手演示 floorMod 的分布是否均匀（10 万个 key 分 " + buckets + " 桶）：");
        Map<Integer, Integer> dist = new HashMap<>();
        for (int i = 0; i < 100_000; i++) {
            int b = Math.floorMod(("user:" + i).hashCode(), buckets);
            dist.merge(b, 1, Integer::sum);
        }
        dist.forEach((k, v) -> System.out.println("    桶 " + k + " : " + v + " 个"));
    }

    // ---------------------------------------------------- 二分查找中点溢出
    private static void midpointOverflow() {
        System.out.println("\n=== 6. 经典的二分查找中点溢出 ===");
        int low = Integer.MAX_VALUE - 10;
        int high = Integer.MAX_VALUE - 2;
        System.out.println("  low  = " + low);
        System.out.println("  high = " + high);
        System.out.println("  (low + high) / 2     = " + ((low + high) / 2) + "   <- 负数，当下标直接越界");
        System.out.println("  low + (high - low)/2 = " + (low + (high - low) / 2) + "   <- 正确");
        System.out.println("  (low + high) >>> 1   = " + ((low + high) >>> 1) + "   <- 也正确（无符号右移）");
        System.out.println();
        System.out.println("这个 bug 在 JDK 的 Arrays.binarySearch 里存在了九年，2006 年才修。");
        System.out.println("Java 8 之后可以直接用 Math.floorDiv 或者记住 low + (high - low) / 2 这个写法。");
    }

    // ------------------------------------------------------------ 检查清单
    private static void checklist() {
        System.out.println("\n=== 7. 检查清单 ===");
        System.out.println("  [ ] 用了 Math.abs 的地方，有没有假设结果非负？");
        System.out.println("  [ ] 取模分桶是 floorMod 还是 abs % n？");
        System.out.println("  [ ] 时间/金额的乘法，第一个操作数是 long 吗？");
        System.out.println("  [ ] 计数器、ID、库存的加减，用了 addExact 吗？");
        System.out.println("  [ ] 自己写的二分查找，中点算法对吗？");
        System.out.println("  [ ] int 除法的结果赋给了 double 吗？(int)1/2 是 0 不是 0.5");
        System.out.println("      1 / 2       = " + (1 / 2));
        System.out.println("      1 / 2.0     = " + (1 / 2.0));
        System.out.println("      1.0 * 1 / 2 = " + (1.0 * 1 / 2));
    }
}
