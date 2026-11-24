import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;

/**
 * 浮点精度：为什么 0.1 + 0.2 != 0.3，以及什么时候该换成 BigDecimal / long。
 * <p>
 * 这不是 Math 类的 bug，是 IEEE 754 二进制浮点的固有特性。
 * 理解它比背住结论重要：二进制没法精确表示 1/10。
 */
public class PrecisionDemo {

    public static void main(String[] args) {
        theClassicCase();
        whyBinaryCannotHold();
        accumulationError();
        howToCompare();
        moneyWithBigDecimal();
        moneyWithLong();
        powAndSqrtAccuracy();
        specialValues();
        summary();
    }

    // ------------------------------------------------------------ 经典现象
    private static void theClassicCase() {
        System.out.println("=== 1. 先看现象 ===");
        System.out.println("  0.1 + 0.2        = " + (0.1 + 0.2));
        System.out.println("  0.1 + 0.2 == 0.3 ? " + (0.1 + 0.2 == 0.3));
        System.out.println("  1.0 - 0.9        = " + (1.0 - 0.9));
        System.out.println("  4.35 * 100       = " + (4.35 * 100) + "   （不是 435.0）");
        System.out.println("  0.7 + 0.1        = " + (0.7 + 0.1));
        System.out.println("  2.0 - 1.1        = " + (2.0 - 1.1));
        System.out.println();
        System.out.println("float 的误差更大，只有约 7 位有效十进制数字：");
        System.out.println("  0.1f + 0.2f            = " + (0.1f + 0.2f) + "   <- 看着像对了");
        System.out.println("  (double)(0.1f + 0.2f)  = " + (double) (0.1f + 0.2f) + "   <- 其实误差比 double 大得多");
        System.out.println("  打印 float 时只输出「能唯一还原这个 float 的最短十进制」，所以误差被藏起来了。");
        System.out.println("  1.1f + 2.2f            = " + (1.1f + 2.2f) + "   （藏不住了）");
        System.out.println("  (float) 16777217       = " + (float) 16777217 + "   （float 连这个整数都存不下）");
    }

    // -------------------------------------------------------- 为什么存不下
    private static void whyBinaryCannotHold() {
        System.out.println("\n=== 2. 为什么存不下 ===");
        System.out.println("十进制里 1/3 写不完：0.3333...");
        System.out.println("二进制里 1/10 同样写不完：0.0001100110011...（1100 无限循环）");
        System.out.println();
        System.out.println("double 用 52 位存小数部分，循环到第 52 位就被截断了。");
        System.out.println("用 BigDecimal 构造函数可以看到 double 里真正存的值：");
        for (double d : new double[]{0.1, 0.2, 0.3, 0.5, 0.25, 4.35}) {
            System.out.println("  " + d + "  ->  " + new BigDecimal(d));
        }
        System.out.println();
        System.out.println("注意 0.5 和 0.25 是精确的 —— 因为它们是 2 的负整数次幂。");
        System.out.println("凡是分母能写成 2^n 的小数（0.5 / 0.25 / 0.125 / 0.75）都精确。");
        System.out.println();
        System.out.println("所以 0.1 + 0.2 实际上是：");
        System.out.println("  " + new BigDecimal(0.1));
        System.out.println("+ " + new BigDecimal(0.2));
        System.out.println("= " + new BigDecimal(0.1 + 0.2));
        System.out.println("而 0.3 存的是：");
        System.out.println("  " + new BigDecimal(0.3));
        System.out.println("两者在第 17 位开始不同，所以 == 返回 false。");
    }

    // ------------------------------------------------------------ 误差累积
    private static void accumulationError() {
        System.out.println("\n=== 3. 误差会累积，循环次数越多越明显 ===");

        double sum = 0;
        for (int i = 0; i < 10; i++) {
            sum += 0.1;
        }
        System.out.println("  0.1 加 10 次      = " + sum + "   （期望 1.0）");

        double sum2 = 0;
        for (int i = 0; i < 1000; i++) {
            sum2 += 0.1;
        }
        System.out.println("  0.1 加 1000 次    = " + sum2 + "   （期望 100.0）");

        double sum3 = 0;
        for (int i = 0; i < 1_000_000; i++) {
            sum3 += 0.1;
        }
        System.out.println("  0.1 加 100 万次   = " + sum3 + "   （期望 100000.0，差了 "
                + String.format("%.8f", sum3 - 100_000) + "）");

        System.out.println("\n更糟的是：double 当循环计数器会漏次或多次");
        int count = 0;
        for (double d = 0.0; d != 1.0; d += 0.1) {
            count++;
            if (count > 20) {
                System.out.println("  for (double d = 0; d != 1.0; d += 0.1) 跑了 20 次还没停 -> 死循环");
                break;
            }
        }
        System.out.println("  浮点数绝对不要用 != 或 == 做循环条件，用整数计数器：");
        for (int i = 0; i <= 10; i++) {
            double d = i * 0.1;
            if (i == 10) {
                System.out.println("    i=10 时 d = " + d + "，循环正常结束");
            }
        }

        System.out.println("\nKahan 求和能把累积误差压下来（补偿求和）：");
        System.out.println("  朴素求和 100 万次 0.1 = " + sum3);
        System.out.println("  Kahan 求和            = " + kahanSum(0.1, 1_000_000));
        System.out.println("  Stream 的 DoubleStream.sum() 内部也用了类似的补偿：");
        System.out.println("    " + java.util.stream.DoubleStream.generate(() -> 0.1).limit(1_000_000).sum());
    }

    /** Kahan 补偿求和：把每次的舍入误差记下来，下一轮加回去 */
    private static double kahanSum(double value, int times) {
        double sum = 0.0;
        double c = 0.0;          // 累积的误差
        for (int i = 0; i < times; i++) {
            double y = value - c;
            double t = sum + y;
            c = (t - sum) - y;   // 这次加法丢掉的部分
            sum = t;
        }
        return sum;
    }

    // ------------------------------------------------------- 怎么比较浮点
    private static void howToCompare() {
        System.out.println("\n=== 4. 浮点怎么比较 ===");

        double a = 0.1 + 0.2;
        double b = 0.3;
        System.out.println("  a = 0.1 + 0.2 = " + a);
        System.out.println("  b = 0.3       = " + b);
        System.out.println();
        System.out.println("写法 1  a == b                        -> " + (a == b) + "   不要用");
        System.out.println("写法 2  Math.abs(a - b) < 1e-9        -> " + (Math.abs(a - b) < 1e-9) + "   常用，绝对误差");
        System.out.println("写法 3  Math.abs(a-b) <= eps*Math.max(|a|,|b|) -> "
                + (Math.abs(a - b) <= 1e-9 * Math.max(Math.abs(a), Math.abs(b))) + "   相对误差，更稳");
        System.out.println("写法 4  BigDecimal.valueOf(a).compareTo(...) -> "
                + (BigDecimal.valueOf(a).setScale(9, RoundingMode.HALF_UP)
                .compareTo(BigDecimal.valueOf(b).setScale(9, RoundingMode.HALF_UP)) == 0));

        System.out.println("\n绝对误差为什么不够用：数越大，一个 ulp 本身就超过阈值了");
        double big1 = 1e17;
        double big2 = 1e17 + 10;
        System.out.println("  1e17 和 1e17+10：");
        System.out.println("    绝对误差法 |a-b| < 1e-9 -> " + (Math.abs(big1 - big2) < 1e-9) + "（判定为不等，但其实它们就是同一个 double）");
        System.out.println("    big1 == big2            -> " + (big1 == big2));
        System.out.println("    Math.ulp(1e17)          = " + Math.ulp(1e17));

        System.out.println("\nDouble.compare / equals 的特殊之处：");
        System.out.println("  Double.compare(0.0, -0.0)        = " + Double.compare(0.0, -0.0) + "   （认为不等）");
        System.out.println("  0.0 == -0.0                      = " + (0.0 == -0.0) + "   （认为相等）");
        System.out.println("  Double.NaN == Double.NaN         = " + (Double.NaN == Double.NaN) + "   （NaN 不等于自己）");
        System.out.println("  Double.compare(NaN, NaN)         = " + Double.compare(Double.NaN, Double.NaN));
        System.out.println("  Double.valueOf(NaN).equals(NaN)  = " + Double.valueOf(Double.NaN).equals(Double.NaN));
        System.out.println("  判断 NaN 只能用 Double.isNaN(x)  = " + Double.isNaN(0.0 / 0.0));
        System.out.println();
        System.out.println("  NaN 不等于自己这件事会影响集合：");
        System.out.println("    List.of(Double.NaN).contains(Double.NaN) = "
                + java.util.List.of(Double.NaN).contains(Double.NaN) + "（contains 用 equals，所以是 true）");
        double[] arr = {Double.NaN};
        System.out.println("    数组里用 == 找 NaN 永远找不到");
        boolean found = false;
        for (double d : arr) {
            if (d == Double.NaN) {
                found = true;
            }
        }
        System.out.println("    found = " + found);
    }

    // ---------------------------------------------------- 金额：BigDecimal
    private static void moneyWithBigDecimal() {
        System.out.println("\n=== 5. 金额方案一：BigDecimal ===");

        System.out.println("先看 double 算钱的后果：");
        double price = 19.99;
        System.out.println("  19.99 × 3 = " + (price * 3) + "   （这次恰好对了）");
        System.out.println("  19.99 × 5 = " + (price * 5) + "   （应该是 99.95）");
        System.out.println("  19.99 × 7 = " + (price * 7) + "   （应该是 139.93）");
        System.out.println("  100.0 - 99.9 = " + (100.0 - 99.9) + "   （应该是 0.1）");
        System.out.println();
        System.out.println("注意「19.99 × 3 恰好对了」才是最难办的地方：");
        System.out.println("  错误只在部分输入上出现，测试很容易全绿，上线后在某个订单金额上爆出来。");

        System.out.println("\nBigDecimal 的正确用法：");
        BigDecimal p = new BigDecimal("19.99");       // 必须字符串构造
        for (int qty : new int[]{3, 5, 7}) {
            BigDecimal total = p.multiply(BigDecimal.valueOf(qty));
            System.out.println("  new BigDecimal(\"19.99\").multiply(" + qty + ") = " + total
                    + "   找零 " + new BigDecimal("200").subtract(total));
        }

        System.out.println("\n三条必须守的规则：");
        System.out.println("  1 用字符串或 valueOf 构造，绝不用 new BigDecimal(double)");
        System.out.println("    new BigDecimal(0.1)       = " + new BigDecimal(0.1));
        System.out.println("    new BigDecimal(\"0.1\")     = " + new BigDecimal("0.1"));
        System.out.println("    BigDecimal.valueOf(0.1)   = " + BigDecimal.valueOf(0.1));

        System.out.println("  2 比较用 compareTo，不用 equals（equals 会比 scale）");
        BigDecimal x = new BigDecimal("1.0");
        BigDecimal y = new BigDecimal("1.00");
        System.out.println("    new BigDecimal(\"1.0\").equals(\"1.00\")    = " + x.equals(y) + "   <- 值一样但 scale 不同");
        System.out.println("    new BigDecimal(\"1.0\").compareTo(\"1.00\") = " + x.compareTo(y) + "   （0 表示相等）");

        System.out.println("  3 divide 必须指定精度和舍入模式，否则除不尽会抛异常");
        try {
            new BigDecimal("10").divide(new BigDecimal("3"));
        } catch (ArithmeticException e) {
            System.out.println("    10.divide(3)                      -> ArithmeticException: " + e.getMessage());
        }
        System.out.println("    10.divide(3, 2, HALF_UP)          = "
                + new BigDecimal("10").divide(new BigDecimal("3"), 2, RoundingMode.HALF_UP));
        System.out.println("    10.divide(3, MathContext.DECIMAL64) = "
                + new BigDecimal("10").divide(new BigDecimal("3"), MathContext.DECIMAL64));

        System.out.println("\nBigDecimal 也是不可变的，所有运算都返回新对象：");
        BigDecimal m = new BigDecimal("100");
        m.add(new BigDecimal("50"));     // 返回值被丢掉了
        System.out.println("    m.add(50); 之后 m = " + m + "   <- 没变，返回值必须接住");
        System.out.println("    m = m.add(50) 之后 = " + m.add(new BigDecimal("50")));
    }

    // ---------------------------------------------------------- 金额：long
    private static void moneyWithLong() {
        System.out.println("\n=== 6. 金额方案二：用 long 存最小货币单位 ===");
        System.out.println("把「元」换成「分」，全程整数运算，不存在精度问题，性能也最好。");
        System.out.println();

        long priceInCents = 1999;         // 19.99 元
        long totalCents = Math.multiplyExact(priceInCents, 3);
        System.out.println("  1999 分 × 3 = " + totalCents + " 分 = " + formatCents(totalCents) + " 元");
        System.out.println("  10000 分 - " + totalCents + " 分 = " + formatCents(10000 - totalCents) + " 元");

        System.out.println("\n要分摊的时候，整数能保证总额不丢：");
        long amount = 10000;    // 100 元
        int people = 3;
        long each = amount / people;
        long remainder = amount % people;
        System.out.println("  100 元平摊给 3 个人：");
        System.out.println("    每人 " + formatCents(each) + " 元，余 " + remainder + " 分");
        for (int i = 0; i < people; i++) {
            long share = each + (i < remainder ? 1 : 0);
            System.out.println("    第 " + (i + 1) + " 人：" + formatCents(share) + " 元");
        }
        long check = 0;
        for (int i = 0; i < people; i++) {
            check += each + (i < remainder ? 1 : 0);
        }
        System.out.println("    合计 " + formatCents(check) + " 元，和原始金额一致：" + (check == amount));

        System.out.println("\n两个方案怎么选：");
        System.out.println("  long 分  ：电商、支付、账务。性能好，但要自己管单位换算和展示");
        System.out.println("  BigDecimal：涉及汇率、利率、多位小数（比如 0.0001 的费率）时更合适");
        System.out.println("  共同点  ：都不要在计算链里出现 double");
    }

    private static String formatCents(long cents) {
        return BigDecimal.valueOf(cents, 2).toPlainString();
    }

    // ------------------------------------------------- pow / sqrt 的精度
    private static void powAndSqrtAccuracy() {
        System.out.println("\n=== 7. Math.pow 不保证精确，Math.sqrt 保证 ===");
        System.out.println("JDK 文档对两者的要求不同：");
        System.out.println("  sqrt  ：误差 0.5 ulp，也就是「正确舍入」，结果是最接近的那个 double");
        System.out.println("  pow   ：误差 1 ulp，允许差一位");
        System.out.println();

        System.out.println("实测本机 10^1 ~ 10^15 的 pow 结果：");
        int mismatch = 0;
        for (int i = 1; i <= 15; i++) {
            long byPow = (long) Math.pow(10, i);
            long real = pow10(i);
            if (byPow != real) {
                mismatch++;
                System.out.println("  10^" + i + " : (long) pow = " + byPow + "，精确值 " + real + "   <<< 差了");
            }
        }
        System.out.println("  不一致的个数：" + mismatch + "（本机全部精确，HotSpot 对整数指数做了优化）");
        System.out.println();
        System.out.println("但「本机对」不等于「规范保证」。文档只承诺 1 ulp，所以换平台、换 JVM、");
        System.out.println("或者指数更大时，(long) Math.pow(10, n) 完全可能给出 999...9 这种少 1 的结果。");
        System.out.println("历史上这类报错在其他语言里很常见（C 的 pow 就有过），不要依赖它。");

        System.out.println("\n安全的做法：");
        System.out.println("  2 的幂      -> 1L << n            = " + (1L << 20));
        System.out.println("  10 的幂     -> 查表或循环乘        = " + pow10(18));
        System.out.println("  大整数幂    -> BigInteger.pow      = " + java.math.BigInteger.TWO.pow(100));
        System.out.println("  需要跨平台一致 -> StrictMath.pow");

        System.out.println("\nsqrt 是精确舍入的，可以放心用于整数判断，但结果仍要小心取整：");
        for (long n : new long[]{4, 15, 16, 999_999_999_999L, 1L << 52}) {
            long r = (long) Math.sqrt(n);
            // 回退一步再向前校正，避免边界上差 1
            while (r * r > n) r--;
            while ((r + 1) * (r + 1) <= n) r++;
            System.out.println("  isqrt(" + n + ") = " + r + "   是完全平方数吗：" + (r * r == n));
        }
    }

    private static long pow10(int n) {
        long r = 1;
        for (int i = 0; i < n; i++) {
            r *= 10;
        }
        return r;
    }

    // ------------------------------------------------------------ 特殊值
    private static void specialValues() {
        System.out.println("\n=== 8. NaN 和 Infinity 的传播 ===");
        System.out.println("它们会沿着计算链一路传下去，而且不抛异常：");
        double nan = 0.0 / 0.0;
        System.out.println("  NaN + 1          = " + (nan + 1));
        System.out.println("  NaN * 0          = " + (nan * 0));
        System.out.println("  Math.max(1, NaN) = " + Math.max(1, nan));
        System.out.println("  Math.sqrt(NaN)   = " + Math.sqrt(nan));
        System.out.println("  Math.round(NaN)  = " + Math.round(nan) + "   <- 突然变成 0，这里是最危险的一环");
        System.out.println();
        System.out.println("  Infinity - Infinity = " + (Double.POSITIVE_INFINITY - Double.POSITIVE_INFINITY));
        System.out.println("  Infinity / Infinity = " + (Double.POSITIVE_INFINITY / Double.POSITIVE_INFINITY));
        System.out.println("  1 / Infinity        = " + (1 / Double.POSITIVE_INFINITY));
        System.out.println();
        System.out.println("NaN 常见来源：0.0/0.0、sqrt(负数)、log(负数)、Infinity - Infinity、");
        System.out.println("             平均值算在空集合上（sum 0 / count 0）");
        System.out.println();
        System.out.println("所以涉及除法的统计代码，第一件事是判断分母：");
        System.out.println("  int[] empty = {}; 求平均");
        int[] empty = {};
        double avgWrong = java.util.Arrays.stream(empty).sum() / (double) empty.length;
        System.out.println("    sum / length        = " + avgWrong);
        System.out.println("    用 OptionalDouble    = " + java.util.Arrays.stream(empty).average());
        System.out.println("    .orElse(0)           = " + java.util.Arrays.stream(empty).average().orElse(0));
        System.out.println();
        System.out.println("  入口处加校验：");
        System.out.println("    if (!Double.isFinite(x)) throw new IllegalArgumentException(...);");
        System.out.println("    Double.isFinite(NaN)      = " + Double.isFinite(nan));
        System.out.println("    Double.isFinite(Infinity) = " + Double.isFinite(Double.POSITIVE_INFINITY));
        System.out.println("    Double.isFinite(1.0)      = " + Double.isFinite(1.0));
    }

    // -------------------------------------------------------------- 总结
    private static void summary() {
        System.out.println("\n=== 9. 怎么选数值类型 ===");
        System.out.println("  计数、下标、ID            -> int / long          精确，快");
        System.out.println("  金额（纯本币）            -> long 存「分」       精确，性能最好");
        System.out.println("  金额（含汇率、费率）      -> BigDecimal          任意精度 + 可控舍入");
        System.out.println("  科学计算、图形、统计      -> double              范围大、够快，误差可接受");
        System.out.println("  概率、权重                -> double              同上");
        System.out.println("  跨机器要位级一致          -> StrictMath + long   Math 允许平台差异");
        System.out.println("  超大整数（加密、阶乘）    -> BigInteger          不会溢出");
        System.out.println();
        System.out.println("一条铁律：钱不要用 double 或 float。");
    }
}
