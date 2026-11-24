import java.util.Arrays;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Math.random() 的用法、区间映射公式，以及它和 new Random() 的关系。
 */
public class MathRandomDemo {

    public static void main(String[] args) {
        whatItReturns();
        rangeFormula();
        commonMistakes();
        whatItIsInside();
        whenToUseWhich();
    }

    // ------------------------------------------------------------ 返回什么
    private static void whatItReturns() {
        System.out.println("=== 1. Math.random() 返回 [0.0, 1.0) 的 double ===");
        System.out.println("  5 次调用：");
        for (int i = 0; i < 5; i++) {
            System.out.println("    " + Math.random());
        }
        System.out.println();
        System.out.println("两个边界要记牢：");
        System.out.println("  能取到 0.0        （概率极小，但存在）");
        System.out.println("  永远取不到 1.0    （右开区间）");
        System.out.println();

        System.out.println("实测 1000 万次的最小值和最大值：");
        double min = 1, max = 0;
        for (int i = 0; i < 10_000_000; i++) {
            double d = Math.random();
            if (d < min) min = d;
            if (d > max) max = d;
        }
        System.out.println("  min = " + min);
        System.out.println("  max = " + max + "   （逼近 1.0 但不等于 1.0）");
        System.out.println("  max < 1.0 ? " + (max < 1.0));
    }

    // ------------------------------------------------------------ 映射公式
    private static void rangeFormula() {
        System.out.println("\n=== 2. 映射到任意区间：公式推导 ===");
        System.out.println("已知 Math.random() ∈ [0, 1)，想得到 [min, max] 的整数。\n");

        System.out.println("第 1 步：乘以区间长度");
        System.out.println("  Math.random() * n           ∈ [0, n)");
        System.out.println("第 2 步：取整（强转截断）");
        System.out.println("  (int)(Math.random() * n)    ∈ {0, 1, ..., n-1}   共 n 个值");
        System.out.println("第 3 步：平移到 min 开始");
        System.out.println("  min + (int)(Math.random() * n)");
        System.out.println("第 4 步：闭区间 [min, max] 一共有 max - min + 1 个值，所以 n = max - min + 1");
        System.out.println();
        System.out.println("最终公式：");
        System.out.println("  (int)(Math.random() * (max - min + 1)) + min      // [min, max] 闭区间");
        System.out.println();

        System.out.println("验证：取 [1, 6]（掷骰子），100 万次的分布");
        int[] counts = new int[8];
        for (int i = 0; i < 1_000_000; i++) {
            int dice = (int) (Math.random() * (6 - 1 + 1)) + 1;
            counts[dice]++;
        }
        for (int i = 0; i <= 7; i++) {
            if (counts[i] > 0 || i == 0 || i == 7) {
                System.out.println("  " + i + " 点 : " + counts[i] + (i == 0 || i == 7 ? "   <- 边界外，应该是 0" : ""));
            }
        }

        System.out.println("\n几个常用区间的写法对照：");
        System.out.println("  [0, 1]  共 2 个值  : (int)(Math.random() * 2)");
        System.out.println("  [0, 99]            : (int)(Math.random() * 100)");
        System.out.println("  [1, 100]           : (int)(Math.random() * 100) + 1");
        System.out.println("  [10, 20]           : (int)(Math.random() * 11) + 10");
        System.out.println("  [-50, 50]          : (int)(Math.random() * 101) - 50");
        System.out.println();
        System.out.println("实测各写法的最小/最大值（各 50 万次）：");
        checkRange("[0, 99]", () -> (int) (Math.random() * 100));
        checkRange("[1, 100]", () -> (int) (Math.random() * 100) + 1);
        checkRange("[10, 20]", () -> (int) (Math.random() * 11) + 10);
        checkRange("[-50, 50]", () -> (int) (Math.random() * 101) - 50);
    }

    private static void checkRange(String label, java.util.function.IntSupplier gen) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int i = 0; i < 500_000; i++) {
            int v = gen.getAsInt();
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        System.out.println("  " + label + " -> 实际 [" + lo + ", " + hi + "]");
    }

    // ------------------------------------------------------------ 常见错误
    private static void commonMistakes() {
        System.out.println("\n=== 3. 四个常见写错的地方 ===");

        System.out.println("错误 1：用 Math.round 取整，两端概率减半");
        System.out.println("  写法：(int) Math.round(Math.random() * 5)  想取 [0, 5]");
        int[] wrong = new int[6];
        for (int i = 0; i < 600_000; i++) {
            wrong[(int) Math.round(Math.random() * 5)]++;
        }
        System.out.println("  60 万次分布：" + Arrays.toString(wrong));
        System.out.println("  0 和 5 的次数只有中间值的一半左右。");
        System.out.println("  原因：映射到 0 的只有 [0, 0.5) 这半格，映射到 1 的是 [0.5, 1.5) 整格。");
        System.out.println("  正确：(int)(Math.random() * 6)");
        int[] right = new int[6];
        for (int i = 0; i < 600_000; i++) {
            right[(int) (Math.random() * 6)]++;
        }
        System.out.println("  正确写法的分布：" + Arrays.toString(right));

        System.out.println("\n错误 2：忘记 +1，取不到上界");
        System.out.println("  想取 [1, 10] 却写成 (int)(Math.random() * 10)  -> 实际是 [0, 9]");
        System.out.println("  想取 [1, 10] 却写成 (int)(Math.random() * 9) + 1 -> 实际是 [1, 9]，10 永远抽不中");
        System.out.println("  抽奖代码里这个 bug 会导致「一等奖从来没人中」，而且不报错。");
        int lo = 11, hi = 0;
        for (int i = 0; i < 200_000; i++) {
            int v = (int) (Math.random() * 9) + 1;
            lo = Math.min(lo, v);
            hi = Math.max(hi, v);
        }
        System.out.println("  实测 (int)(Math.random() * 9) + 1 的范围：[" + lo + ", " + hi + "]");

        System.out.println("\n错误 3：先取整再乘，结果永远是 0");
        System.out.println("  (int) Math.random() * 100  ->  强转优先级高于乘法！");
        System.out.println("  等价于 ((int) Math.random()) * 100 = 0 * 100 = 0");
        int zero = 0;
        for (int i = 0; i < 1000; i++) {
            zero += (int) Math.random() * 100;
        }
        System.out.println("  累加 1000 次的结果：" + zero + "   <- 永远是 0");
        System.out.println("  括号位置很关键：(int)(Math.random() * 100)");

        System.out.println("\n错误 4：用整数除法算概率");
        System.out.println("  if (Math.random() < 1 / 3) ...   ->  1 / 3 是整数除法，等于 0");
        System.out.println("  1 / 3   = " + (1 / 3) + "   条件永远不成立（Math.random() 几乎不会等于 0）");
        System.out.println("  1 / 3.0 = " + (1 / 3.0));
        int hit = 0;
        for (int i = 0; i < 300_000; i++) {
            if (Math.random() < 1 / 3) hit++;
        }
        System.out.println("  写 1 / 3 时 30 万次命中 " + hit + " 次");
        hit = 0;
        for (int i = 0; i < 300_000; i++) {
            if (Math.random() < 1 / 3.0) hit++;
        }
        System.out.println("  写 1 / 3.0 时命中 " + hit + " 次（约 33.3%）");
    }

    // ---------------------------------------------------------- 内部实现
    private static void whatItIsInside() {
        System.out.println("\n=== 4. Math.random() 内部就是一个共享的 Random ===");
        System.out.println("JDK 的实现（简化）：");
        System.out.println("  private static final class RandomNumberGeneratorHolder {");
        System.out.println("      static final Random randomNumberGenerator = new Random();");
        System.out.println("  }");
        System.out.println("  public static double random() {");
        System.out.println("      return RandomNumberGeneratorHolder.randomNumberGenerator.nextDouble();");
        System.out.println("  }");
        System.out.println();
        System.out.println("三个推论：");
        System.out.println("  1 它就是 new Random().nextDouble()，底层算法完全一样，随机性没有任何优势");
        System.out.println("  2 全进程共享【一个】实例。多线程高并发调用时，所有线程抢同一个 AtomicLong，");
        System.out.println("    会有 CAS 竞争。并发场景用 ThreadLocalRandom 更快（见 s05_modern）");
        System.out.println("  3 没法设种子，所以用了 Math.random() 的代码天生不可复现，测试不好写");
        System.out.println();
        System.out.println("它唯一的优势是「不用 new、一行搞定」。");

        System.out.println("\n一个小对比：生成 1000 万个随机整数的耗时");
        long t1 = time(() -> {
            long s = 0;
            for (int i = 0; i < 10_000_000; i++) s += (int) (Math.random() * 100);
            return s;
        });
        Random r = new Random();
        long t2 = time(() -> {
            long s = 0;
            for (int i = 0; i < 10_000_000; i++) s += r.nextInt(100);
            return s;
        });
        long t3 = time(() -> {
            long s = 0;
            for (int i = 0; i < 10_000_000; i++) s += ThreadLocalRandom.current().nextInt(100);
            return s;
        });
        System.out.println("  Math.random()                      " + t1 + " ms");
        System.out.println("  复用的 Random.nextInt(100)          " + t2 + " ms");
        System.out.println("  ThreadLocalRandom.nextInt(100)     " + t3 + " ms");
        System.out.println("  单线程下差距不大（都在同一量级），多线程才会拉开，见 s05_modern。");
    }

    private static long time(java.util.function.Supplier<Long> task) {
        task.get();                       // 预热
        long start = System.nanoTime();
        task.get();
        return (System.nanoTime() - start) / 1_000_000;
    }

    // ------------------------------------------------------------ 怎么选
    private static void whenToUseWhich() {
        System.out.println("\n=== 5. Math.random() / Random / ThreadLocalRandom 怎么选 ===");
        System.out.println("  随手写个 demo、脚本                -> Math.random()");
        System.out.println("  要指定种子、要可复现（测试）        -> new Random(seed)");
        System.out.println("  要批量生成                          -> random.ints(...) 流");
        System.out.println("  并发环境（Web 后端几乎都是）        -> ThreadLocalRandom.current()");
        System.out.println("  要正态分布、特定分布                -> Random.nextGaussian / RandomGenerator");
        System.out.println("  token / 密码 / 密钥 / 验证码        -> SecureRandom，别无选择");
        System.out.println();
        System.out.println("建议：业务代码里把 Math.random() 换成 ThreadLocalRandom.current().nextInt(n)。");
        System.out.println("  既避免了手写 (int)(Math.random() * n) 的区间错误，又没有竞争，还更快。");
        System.out.println("  Math.random() * n            -> 要自己处理取整和 +1");
        System.out.println("  ThreadLocalRandom.current().nextInt(min, max)  -> 直接表达区间，不会写错");
        System.out.println();
        System.out.println("  例：取 [1, 100] -> ThreadLocalRandom.current().nextInt(1, 101) = "
                + ThreadLocalRandom.current().nextInt(1, 101));
    }
}
