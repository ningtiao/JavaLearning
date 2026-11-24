/**
 * Math 类的基础用法：常量、绝对值、最值、幂与开方、三角与对数、JDK 新增方法。
 * <p>
 * Math 是 java.lang 下的工具类，特点：
 * - final 类，构造方法是 private，不能 new、不能继承
 * - 所有方法都是 static，直接 Math.xxx() 调用
 * - 不需要 import
 */
public class MathBasicDemo {

    public static void main(String[] args) {
        constants();
        absAndMinMax();
        powerAndRoot();
        signAndMisc();
        trigAndLog();
        jdkNewMethods();
        strictMath();
    }

    // ------------------------------------------------------------ 两个常量
    private static void constants() {
        System.out.println("=== 1. Math 只有两个常量 ===");
        System.out.println("Math.PI = " + Math.PI + "   （圆周率，double）");
        System.out.println("Math.E  = " + Math.E + "   （自然对数的底）");

        System.out.println("\n它们都是 double，所以本身就是近似值：");
        System.out.println("  PI 的二进制精度只到约 15~17 位十进制有效数字");
        System.out.println("  真实 π = 3.14159265358979323846...");
        System.out.println("  Math.PI = " + Math.PI + "（到第 16 位就停了）");

        System.out.println("\n顺手记一下：Math 不能被实例化");
        System.out.println("  new Math()     -> 编译错误，构造方法是 private");
        System.out.println("  class A extends Math -> 编译错误，Math 是 final");
    }

    // -------------------------------------------------------- abs/max/min
    private static void absAndMinMax() {
        System.out.println("\n=== 2. 绝对值、最大值、最小值 ===");

        System.out.println("abs 取绝对值（有 int/long/float/double 四个重载）：");
        System.out.println("  Math.abs(-10)    = " + Math.abs(-10));
        System.out.println("  Math.abs(10)     = " + Math.abs(10));
        System.out.println("  Math.abs(-3.5)   = " + Math.abs(-3.5));
        System.out.println("  Math.abs(-0.0)   = " + Math.abs(-0.0) + "   （负零变正零）");

        System.out.println("\nmax / min 每次只比两个数：");
        System.out.println("  Math.max(3, 7)        = " + Math.max(3, 7));
        System.out.println("  Math.min(3, 7)        = " + Math.min(3, 7));
        System.out.println("  Math.max(3, 7.5)      = " + Math.max(3, 7.5) + "   （int 提升为 double）");

        System.out.println("\n比三个数要套两层：");
        int a = 3, b = 9, c = 5;
        System.out.println("  Math.max(Math.max(3, 9), 5) = " + Math.max(Math.max(a, b), c));
        System.out.println("  集合里求最值别套 Math，用流：");
        System.out.println("    IntStream.of(3, 9, 5).max().getAsInt() = "
                + java.util.stream.IntStream.of(a, b, c).max().getAsInt());

        System.out.println("\n浮点的 max/min 对 NaN 和 ±0.0 有特殊约定：");
        System.out.println("  Math.max(1.0, Double.NaN) = " + Math.max(1.0, Double.NaN) + "   （只要有 NaN，结果就是 NaN）");
        System.out.println("  Math.max(0.0, -0.0)       = " + Math.max(0.0, -0.0) + "   （正零大于负零）");
        System.out.println("  Math.min(0.0, -0.0)       = " + Math.min(0.0, -0.0));
    }

    // ------------------------------------------------------- 幂运算与开方
    private static void powerAndRoot() {
        System.out.println("\n=== 3. 幂运算与开方 ===");

        System.out.println("pow(a, b) 算 a 的 b 次方，返回值一定是 double：");
        System.out.println("  Math.pow(2, 10)   = " + Math.pow(2, 10) + "   （不是 1024，是 1024.0）");
        System.out.println("  Math.pow(2, 0.5)  = " + Math.pow(2, 0.5) + "   （指数可以是小数）");
        System.out.println("  Math.pow(2, -2)   = " + Math.pow(2, -2));
        System.out.println("  Math.pow(-8, 1.0/3) = " + Math.pow(-8, 1.0 / 3) + "   （负数开奇次方得 NaN，要用 cbrt）");

        System.out.println("\n要 int 结果得强转，注意别丢精度：");
        int p = (int) Math.pow(2, 10);
        System.out.println("  (int) Math.pow(2, 10) = " + p);
        System.out.println("  小的 2 的幂直接位移更快更准：1 << 10 = " + (1 << 10));

        System.out.println("\nsqrt 开平方、cbrt 开立方：");
        System.out.println("  Math.sqrt(16)   = " + Math.sqrt(16));
        System.out.println("  Math.sqrt(2)    = " + Math.sqrt(2));
        System.out.println("  Math.sqrt(-1)   = " + Math.sqrt(-1) + "   （负数不抛异常，返回 NaN）");
        System.out.println("  Math.cbrt(27)   = " + Math.cbrt(27));
        System.out.println("  Math.cbrt(-27)  = " + Math.cbrt(-27) + "   （立方根支持负数）");

        System.out.println("\nhypot(x, y) 算直角三角形斜边，等价 sqrt(x*x + y*y) 但不会中途溢出：");
        System.out.println("  Math.hypot(3, 4)  = " + Math.hypot(3, 4));
        double big = 1e200;
        System.out.println("  x = y = 1e200 时：");
        System.out.println("    Math.sqrt(x*x + y*y) = " + Math.sqrt(big * big + big * big) + "   （x*x 先溢出成 Infinity）");
        System.out.println("    Math.hypot(x, y)     = " + Math.hypot(big, big) + "   （内部做了缩放，结果正确）");

        System.out.println("\nexp / expm1：");
        System.out.println("  Math.exp(1)      = " + Math.exp(1) + "   （e 的 1 次方）");
        System.out.println("  Math.expm1(1e-10) = " + Math.expm1(1e-10) + "   （算 e^x - 1，x 很小时精度远高于 exp(x)-1）");
        System.out.println("  Math.exp(1e-10) - 1 = " + (Math.exp(1e-10) - 1) + "   <- 丢了有效位");
    }

    // ----------------------------------------------------- 符号与零散方法
    private static void signAndMisc() {
        System.out.println("\n=== 4. 符号判断与零散方法 ===");

        System.out.println("signum 取符号（返回 double）：");
        System.out.println("  Math.signum(-8.5) = " + Math.signum(-8.5));
        System.out.println("  Math.signum(0.0)  = " + Math.signum(0.0));
        System.out.println("  Math.signum(8.5)  = " + Math.signum(8.5));
        System.out.println("  整数版用 Integer.signum(-8) = " + Integer.signum(-8));

        System.out.println("\ncopySign 把第二个数的符号搬到第一个数上：");
        System.out.println("  Math.copySign(3.0, -1.0) = " + Math.copySign(3.0, -1.0));

        System.out.println("\nIEEEremainder 和 % 的区别（取余方向不同）：");
        System.out.println("  5.0 % 3.0                  = " + (5.0 % 3.0) + "   （结果符号跟被除数）");
        System.out.println("  Math.IEEEremainder(5, 3)   = " + Math.IEEEremainder(5, 3) + "   （结果取最接近 0 的那个）");

        System.out.println("\nulp 看某个 double 的最小可分辨间隔，判断浮点精度时有用：");
        System.out.println("  Math.ulp(1.0)    = " + Math.ulp(1.0));
        System.out.println("  Math.ulp(1e16)   = " + Math.ulp(1e16) + "   （数越大，间隔越大，所以 1e16 加 1 可能没变化）");
        System.out.println("  1e16 + 1 == 1e16 ? " + (1e16 + 1 == 1e16));
    }

    // ------------------------------------------------------- 三角与对数
    private static void trigAndLog() {
        System.out.println("\n=== 5. 三角函数与对数 ===");

        System.out.println("三角函数的参数是【弧度】不是角度，一定要先转换：");
        System.out.println("  Math.sin(30)                      = " + Math.sin(30) + "   <- 这是 30 弧度，不是 30 度");
        System.out.println("  Math.sin(Math.toRadians(30))      = " + Math.sin(Math.toRadians(30)) + "   （30 度，接近 0.5）");
        System.out.println("  Math.toRadians(180)               = " + Math.toRadians(180));
        System.out.println("  Math.toDegrees(Math.PI)           = " + Math.toDegrees(Math.PI));

        System.out.println("\n注意三角函数的结果也是近似值：");
        System.out.println("  Math.sin(Math.toRadians(30)) == 0.5 ? "
                + (Math.sin(Math.toRadians(30)) == 0.5));
        System.out.println("  Math.cos(Math.toRadians(90))      = " + Math.cos(Math.toRadians(90))
                + "   （数学上是 0，这里是 6.1e-17）");
        System.out.println("  所以判断三角结果要用「差值小于阈值」，不能用 ==");

        System.out.println("\natan2(y, x) 算向量与 x 轴正方向的夹角，比 atan(y/x) 好用（能区分四个象限、x=0 不报错）：");
        System.out.println("  Math.toDegrees(Math.atan2(1, 1))   = " + Math.toDegrees(Math.atan2(1, 1)));
        System.out.println("  Math.toDegrees(Math.atan2(1, -1))  = " + Math.toDegrees(Math.atan2(1, -1)));
        System.out.println("  Math.toDegrees(Math.atan2(1, 0))   = " + Math.toDegrees(Math.atan2(1, 0)));

        System.out.println("\n对数只有自然对数 log 和常用对数 log10，没有 log2：");
        System.out.println("  Math.log(Math.E)  = " + Math.log(Math.E));
        System.out.println("  Math.log10(1000)  = " + Math.log10(1000));
        System.out.println("  Math.log(0)       = " + Math.log(0) + "   （不抛异常）");
        System.out.println("  Math.log(-1)      = " + Math.log(-1));

        System.out.println("\n要算 log2 有两种办法：");
        System.out.println("  换底公式 Math.log(1024) / Math.log(2) = " + (Math.log(1024) / Math.log(2)));
        System.out.println("  整数场景直接用位数（更快且精确）：");
        System.out.println("    31 - Integer.numberOfLeadingZeros(1024) = "
                + (31 - Integer.numberOfLeadingZeros(1024)));
        System.out.println("  换底公式会有精度问题，比如：");
        for (int n : new int[]{8, 1 << 29}) {
            System.out.println("    n = " + n + " -> log(n)/log(2) = " + (Math.log(n) / Math.log(2)));
        }
    }

    // ----------------------------------------------------- JDK 新增方法
    private static void jdkNewMethods() {
        System.out.println("\n=== 6. 容易被忽略的新方法（JDK 18 / 21） ===");

        System.out.println("Math.ceilDiv / Math.floorDiv（JDK 18 补齐了 ceilDiv）：");
        System.out.println("  向上取整的整数除法，不用再写 (int) Math.ceil(a / (double) b)");
        System.out.println("  Math.ceilDiv(10, 3)  = " + Math.ceilDiv(10, 3) + "   （10 条数据每页 3 条，要 4 页）");
        System.out.println("  Math.ceilDiv(9, 3)   = " + Math.ceilDiv(9, 3));
        System.out.println("  Math.floorDiv(10, 3) = " + Math.floorDiv(10, 3));

        System.out.println("\nMath.clamp（JDK 21 新增）：把值限制在区间内");
        System.out.println("  Math.clamp(150, 0, 100) = " + Math.clamp(150, 0, 100));
        System.out.println("  Math.clamp(-20, 0, 100) = " + Math.clamp(-20, 0, 100));
        System.out.println("  Math.clamp(66, 0, 100)  = " + Math.clamp(66, 0, 100));
        System.out.println("  以前得写 Math.max(0, Math.min(100, value))，容易写反");
        System.out.println("  注意：min > max 时抛 IllegalArgumentException");
        try {
            Math.clamp(5, 100, 0);
        } catch (IllegalArgumentException e) {
            System.out.println("    Math.clamp(5, 100, 0) -> IllegalArgumentException: " + e.getMessage());
        }

        System.out.println("\nMath.fma（融合乘加，a*b+c 只舍入一次，精度更高）：");
        System.out.println("  算 0.1 * 0.1 - 0.01，精确答案是 9.0205620750794e-19");
        System.out.println("  0.1 * 0.1 - 0.01      = " + (0.1 * 0.1 - 0.01) + "   <- 乘法先舍入一次，误差放大了约一倍");
        System.out.println("  Math.fma(0.1, 0.1, -0.01) = " + Math.fma(0.1, 0.1, -0.01) + "   <- 正确");
        System.out.println("  用在数值积分、矩阵乘法、误差补偿这类要累积很多次乘加的地方。");
    }

    // ---------------------------------------------------------- StrictMath
    private static void strictMath() {
        System.out.println("\n=== 7. Math 和 StrictMath 的区别 ===");
        System.out.println("Math：允许各平台用硬件指令加速，结果可能有 1~2 ulp 的平台差异");
        System.out.println("StrictMath：结果在所有平台逐位一致，但可能慢一些");
        System.out.println();
        System.out.println("  Math.sin(1.0)       = " + Math.sin(1.0));
        System.out.println("  StrictMath.sin(1.0) = " + StrictMath.sin(1.0));
        System.out.println("  本机两者是否相同：" + (Math.sin(1.0) == StrictMath.sin(1.0)));
        System.out.println();
        System.out.println("什么时候必须用 StrictMath：跨机器的计算结果要完全一致");
        System.out.println("（分布式一致性校验、游戏的确定性物理模拟、回放系统）。");
        System.out.println("日常业务代码用 Math 就够了。");
    }
}
