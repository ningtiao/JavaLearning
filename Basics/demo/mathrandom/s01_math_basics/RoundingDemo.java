import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * 四个取整方法的区别：ceil / floor / round / rint。
 * <p>
 * 这是 Math 里最容易记混的一组，尤其是负数和 .5 的情况。
 */
public class RoundingDemo {

    public static void main(String[] args) {
        fourMethods();
        comparisonTable();
        roundIsNotSymmetric();
        rintBankersRounding();
        roundReturnType();
        theFamousEdgeCase();
        truncationByCast();
        roundToDecimalPlaces();
        summary();
    }

    // ------------------------------------------------------------ 四个方法
    private static void fourMethods() {
        System.out.println("=== 1. 四个方法各自的定义 ===");
        System.out.println("ceil(x)  向上取整：不小于 x 的最小整数   返回 double");
        System.out.println("floor(x) 向下取整：不大于 x 的最大整数   返回 double");
        System.out.println("round(x) 四舍五入：floor(x + 0.5)       返回 long（或 int）");
        System.out.println("rint(x)  就近取整：遇 .5 取【偶数】      返回 double");
        System.out.println();
        System.out.println("记住 round 的真实定义是 floor(x + 0.5)，所有「反直觉」都能由它推出来。");
    }

    // -------------------------------------------------------------- 对照表
    private static void comparisonTable() {
        System.out.println("\n=== 2. 对照表（重点看负数那几行） ===");
        double[] values = {2.9, 2.5, 2.1, 2.0, 0.5, 0.0, -0.4, -0.5, -2.1, -2.5, -2.9};

        System.out.printf("%-8s %-8s %-8s %-8s %-8s %-8s%n",
                "x", "ceil", "floor", "round", "rint", "(long)x");
        System.out.println("-".repeat(52));
        for (double v : values) {
            System.out.printf("%-8s %-8s %-8s %-8s %-8s %-8s%n",
                    v, Math.ceil(v), Math.floor(v), Math.round(v), Math.rint(v), (long) v);
        }

        System.out.println("\n三个值得停下来看的地方：");
        System.out.println("  Math.round(-2.5) = " + Math.round(-2.5)
                + "   不是 -3！因为 floor(-2.5 + 0.5) = floor(-2.0) = -2");
        System.out.println("  Math.round(-0.5) = " + Math.round(-0.5)
                + "    因为 floor(-0.5 + 0.5) = floor(0.0) = 0");
        System.out.println("  Math.ceil(-0.5)  = " + Math.ceil(-0.5)
                + " 是【负零】，不是 0.0。打印出来带负号");
        System.out.println("    -0.0 == 0.0 ? " + (-0.0 == 0.0) + "（比较时相等，但打印和 Double.equals 不同）");
        System.out.println("    Double.valueOf(-0.0).equals(0.0) = " + Double.valueOf(-0.0).equals(0.0));
    }

    // ------------------------------------------------------- round 不对称
    private static void roundIsNotSymmetric() {
        System.out.println("\n=== 3. round 对正负数不对称，统计场景会系统性偏高 ===");

        System.out.println("正数 .5 向上，负数 .5 也向上（都是朝 +∞ 方向）：");
        System.out.println("  round(2.5)  = " + Math.round(2.5) + "    （远离 0）");
        System.out.println("  round(-2.5) = " + Math.round(-2.5) + "   （靠近 0）");
        System.out.println("  round(-x) == -round(x) 吗？ " + (Math.round(-2.5) == -Math.round(2.5)));

        System.out.println("\n实测偏差：对 -100.5 ~ 100.5 之间所有 x.5 做 round 再求和");
        long sum = 0;
        int count = 0;
        for (double v = -100.5; v <= 100.5; v += 1.0) {
            sum += Math.round(v);
            count++;
        }
        System.out.println("  " + count + " 个值，数学期望和 = 0，实际 round 后的和 = " + sum);
        System.out.println("  每个负的 .5 都向上偏了 1，合计偏差 " + sum);

        System.out.println("\n如果需要「对称四舍五入」（远离 0），自己包一个：");
        for (double v : new double[]{2.5, -2.5, 2.4, -2.4}) {
            System.out.println("  halfAwayFromZero(" + v + ") = " + halfAwayFromZero(v));
        }
    }

    /** 四舍五入，.5 一律远离 0，正负对称 */
    private static long halfAwayFromZero(double x) {
        return (long) (x < 0 ? -Math.round(-x) : Math.round(x));
    }

    // -------------------------------------------------------------- rint
    private static void rintBankersRounding() {
        System.out.println("\n=== 4. rint 的「银行家舍入」：遇 .5 取偶数 ===");
        for (double v : new double[]{0.5, 1.5, 2.5, 3.5, 4.5, -0.5, -1.5, -2.5}) {
            System.out.printf("  rint(%5s) = %-6s  round(%5s) = %s%n",
                    v, Math.rint(v), v, Math.round(v));
        }
        System.out.println("\n为什么要这样？因为 .5 一半向上、一半向下，大量数据求和不会系统性偏高。");

        System.out.println("\n实测对比：对 0.5, 1.5, 2.5 ... 99.5 共 100 个值求和");
        double trueSum = 0, roundSum = 0, rintSum = 0;
        for (double v = 0.5; v < 100; v += 1.0) {
            trueSum += v;
            roundSum += Math.round(v);
            rintSum += Math.rint(v);
        }
        System.out.println("  精确和 = " + trueSum);
        System.out.println("  round  = " + roundSum + "   偏差 " + (roundSum - trueSum));
        System.out.println("  rint   = " + rintSum + "   偏差 " + (rintSum - trueSum));
        System.out.println("\n这就是财务系统默认用 HALF_EVEN（银行家舍入）的原因。");
        System.out.println("  BigDecimal 的 HALF_EVEN 等价于 rint：");
        System.out.println("    new BigDecimal(\"2.5\").setScale(0, HALF_EVEN) = "
                + new BigDecimal("2.5").setScale(0, RoundingMode.HALF_EVEN));
        System.out.println("    new BigDecimal(\"3.5\").setScale(0, HALF_EVEN) = "
                + new BigDecimal("3.5").setScale(0, RoundingMode.HALF_EVEN));
    }

    // -------------------------------------------------- round 的返回类型
    private static void roundReturnType() {
        System.out.println("\n=== 5. round 的返回类型有两个版本，接错了会丢精度 ===");
        System.out.println("  Math.round(double) 返回 long");
        System.out.println("  Math.round(float)  返回 int    <- 容易踩");
        System.out.println();

        double d = 3.7;
        float f = 3.7f;
        long l1 = Math.round(d);
        int i1 = Math.round(f);
        System.out.println("  Math.round(3.7)  赋给 long -> " + l1);
        System.out.println("  Math.round(3.7f) 赋给 int  -> " + i1);
        System.out.println("  long x = Math.round(3.7); int y = Math.round(3.7); <- 第二句编译错误（long 不能自动窄化为 int）");

        System.out.println("\n大数字时 float 版会被 int 截断：");
        double bigD = 3_000_000_000.7;
        float bigF = 3_000_000_000.7f;
        System.out.println("  Math.round(3000000000.7)  = " + Math.round(bigD) + "   （long，正确）");
        System.out.println("  Math.round(3000000000.7f) = " + Math.round(bigF)
                + "   （int，已经溢出到 Integer.MAX_VALUE = " + Integer.MAX_VALUE + "）");

        System.out.println("\n特殊值的处理：");
        System.out.println("  Math.round(Double.NaN)              = " + Math.round(Double.NaN) + "   （NaN 变 0，很容易静默出错）");
        System.out.println("  Math.round(Double.POSITIVE_INFINITY)= " + Math.round(Double.POSITIVE_INFINITY));
        System.out.println("  Math.ceil(Double.NaN)               = " + Math.ceil(Double.NaN) + "   （ceil/floor 保持 NaN）");
        System.out.println("  计算链里出现 NaN 时，round 会把它变成 0 而不报错，排查起来很痛苦。");
    }

    // -------------------------------------------------------- 著名边界值
    private static void theFamousEdgeCase() {
        System.out.println("\n=== 6. 一个著名的边界值：0.49999999999999994 ===");
        double x = 0.49999999999999994;
        System.out.println("  x = " + x + "（比 0.5 小）");
        System.out.println("  Math.round(x) = " + Math.round(x) + "   （JDK 7 之后是 0，正确）");
        System.out.println("  但如果真按 floor(x + 0.5) 手算：");
        System.out.println("    x + 0.5      = " + (x + 0.5) + "   <- 浮点加法把它拉到了 1.0！");
        System.out.println("    floor(x+0.5) = " + Math.floor(x + 0.5));
        System.out.println();
        System.out.println("JDK 6 及之前的 Math.round 就是这么实现的，所以返回 1（JDK-6430675）。");
        System.out.println("现在 Math.round 内部直接操作 double 的二进制位，不再做这个加法。");
        System.out.println("启示：自己手写 floor(x + 0.5) 当四舍五入是不安全的，直接用 Math.round。");
    }

    // ------------------------------------------------------------ 强转截断
    private static void truncationByCast() {
        System.out.println("\n=== 7. (int) 强转是「截断」，不是四舍五入 ===");
        for (double v : new double[]{3.9, 3.1, -3.9, -3.1}) {
            System.out.printf("  (int) %-6s = %-5s   Math.round = %-5s   Math.floor = %s%n",
                    v, (int) v, Math.round(v), Math.floor(v));
        }
        System.out.println("\n强转是朝 0 方向丢掉小数部分，等价于：");
        System.out.println("  正数 -> floor，负数 -> ceil");

        System.out.println("\n而且强转【不会】报溢出，直接给你一个错的值：");
        System.out.println("  (int) 1e10          = " + (int) 1e10 + "   （= Integer.MAX_VALUE）");
        System.out.println("  (int) Double.NaN    = " + (int) Double.NaN);
        System.out.println("  Math.toIntExact((long) 1e10) 会抛异常，更安全：");
        try {
            Math.toIntExact((long) 1e10);
        } catch (ArithmeticException e) {
            System.out.println("    -> ArithmeticException: " + e.getMessage());
        }
    }

    // --------------------------------------------------- 保留小数位
    private static void roundToDecimalPlaces() {
        System.out.println("\n=== 8. 保留 N 位小数：三种写法和各自的问题 ===");

        double price = 1.005;
        System.out.println("目标：把 " + price + " 保留 2 位小数（期望 1.01）\n");

        double r1 = Math.round(price * 100) / 100.0;
        System.out.println("写法 A  Math.round(x * 100) / 100.0  = " + r1 + "   <- 错了！");
        System.out.println("        原因：1.005 的 double 实际值是 " + new BigDecimal(price));
        System.out.println("        乘 100 得 " + (price * 100) + "，round 后是 " + Math.round(price * 100));

        String r2 = String.format("%.2f", price);
        System.out.println("\n写法 B  String.format(\"%.2f\", x)    = " + r2 + "   <- 对了，但原因有点绕");
        System.out.println("        Formatter 先把 double 转成【最短的十进制表示】\"1.005\"，再按 HALF_UP 舍入，");
        System.out.println("        所以它看到的是 1.005 而不是 1.00499...。这跟写法 A 的路径完全不同。");
        System.out.println("        换句话说：同一个 double，Math.round 说 1.00，String.format 说 1.01。");

        BigDecimal r3 = new BigDecimal("1.005").setScale(2, RoundingMode.HALF_UP);
        System.out.println("\n写法 C  new BigDecimal(\"1.005\").setScale(2, HALF_UP) = " + r3 + "   <- 正确");
        System.out.println("        关键：BigDecimal 必须用【字符串】构造，用 double 构造等于把误差也带进去：");
        System.out.println("        new BigDecimal(1.005) = " + new BigDecimal(1.005));
        System.out.println("        BigDecimal.valueOf(1.005) = " + BigDecimal.valueOf(1.005)
                + "   （内部走 Double.toString，这个可以用）");

        System.out.println("\n结论：");
        System.out.println("  展示用途（页面上显示百分比、评分）-> String.format 够了");
        System.out.println("  金额、计费、对账 -> 全程 BigDecimal，字符串构造，显式指定 RoundingMode");
        System.out.println("  千万不要用 Math.round(x*100)/100.0 处理钱");
    }

    // -------------------------------------------------------------- 总结
    private static void summary() {
        System.out.println("\n=== 9. 一句话选择指南 ===");
        System.out.println("  分页算总页数            -> Math.ceilDiv(total, size)（JDK 18+）或 Math.ceil");
        System.out.println("  算「够不够装满」        -> Math.floor / 整数除法");
        System.out.println("  展示四舍五入的整数     -> Math.round");
        System.out.println("  大量数据求和求平均     -> Math.rint 或 BigDecimal HALF_EVEN");
        System.out.println("  钱                      -> BigDecimal，不要碰 double");
        System.out.println("  只想丢掉小数部分       -> (long) 强转，但要先确认不会溢出");
    }
}
