import java.util.Arrays;
import java.util.Random;
import java.util.stream.IntStream;

/**
 * java.util.Random 的基础用法：构造、各种 nextXxx、种子、流式 API。
 * <p>
 * 核心认知：Random 产生的是【伪随机数】—— 由一个算法从种子推导出来的确定序列。
 * 种子相同，序列就完全相同。这既是它的最大限制，也是它最有用的特性（可复现）。
 */
public class RandomBasicDemo {

    public static void main(String[] args) {
        construct();
        sameSeedSameSequence();
        nextIntVariants();
        otherNextMethods();
        gaussian();
        streamApi();
        howItWorks();
        shuffleArrayBasics();
    }

    // -------------------------------------------------------------- 构造
    private static void construct() {
        System.out.println("=== 1. 两种构造方式 ===");
        System.out.println("new Random()      用「当前时间 + 一个原子递增量」做种子，每次都不一样");
        System.out.println("new Random(seed)  指定种子，序列完全确定");
        System.out.println();

        Random r1 = new Random();
        Random r2 = new Random();
        System.out.println("  两个 new Random() 的前 5 个数：");
        System.out.println("    r1 : " + Arrays.toString(r1.ints(5, 0, 100).toArray()));
        System.out.println("    r2 : " + Arrays.toString(r2.ints(5, 0, 100).toArray()));
        System.out.println("  不一样（JDK 8 之后用了 seedUniquifier，即使同一毫秒创建也不会撞）");

        System.out.println("\n  指定种子 42：");
        System.out.println("    " + Arrays.toString(new Random(42).ints(5, 0, 100).toArray()));
        System.out.println("    " + Arrays.toString(new Random(42).ints(5, 0, 100).toArray()));
        System.out.println("  完全一致。单元测试里就靠这个让随机逻辑可复现。");
    }

    // ---------------------------------------------------- 同种子同序列
    private static void sameSeedSameSequence() {
        System.out.println("\n=== 2. 「同种子同序列」的实际用途 ===");

        System.out.println("用途一：单元测试可复现");
        System.out.println("  测试里写 new Random(12345)，每次 CI 跑出来的数据一样，失败能重现。");
        Random test = new Random(12345);
        System.out.println("  Random(12345) 前 3 个 int : " + test.nextInt() + ", " + test.nextInt() + ", " + test.nextInt());

        System.out.println("\n用途二：游戏/业务的「随机种子」玩法");
        System.out.println("  地图生成、副本关卡：存一个 int 种子就能完整还原整张地图，不用存地图本身。");
        printMap(2026);
        printMap(2026);
        printMap(777);

        System.out.println("\n用途三：性能压测的可比较数据集");
        System.out.println("  用固定种子生成测试数据，两次跑的数据完全一致，性能数字才可比。");

        System.out.println("\n反面：绝不能用在安全场景");
        System.out.println("  种子只有 48 位，而且 new Random() 的种子跟时间强相关。");
        System.out.println("  如果你用 new Random(System.currentTimeMillis()) 生成找回密码的 token，");
        System.out.println("  攻击者按时间范围穷举几千个种子就能把你的 token 全算出来。");
    }

    private static void printMap(int seed) {
        Random r = new Random(seed);
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 20; i++) {
            sb.append(r.nextInt(10) < 3 ? '#' : '.');
        }
        System.out.println("  seed=" + seed + " -> " + sb);
    }

    // -------------------------------------------------------- nextInt 家族
    private static void nextIntVariants() {
        System.out.println("\n=== 3. nextInt 的三个重载，区间是左闭右开 ===");
        Random r = new Random(1);

        System.out.println("nextInt()               全 int 范围，可能是负数");
        System.out.println("  " + Arrays.toString(new Random(1).ints(5).toArray()));

        System.out.println("\nnextInt(bound)          [0, bound)，不含 bound");
        System.out.println("  nextInt(10) 取 20 次：" + Arrays.toString(new Random(1).ints(20, 0, 10).toArray()));
        int[] counts = new int[10];
        Random r2 = new Random(1);
        for (int i = 0; i < 100_000; i++) {
            counts[r2.nextInt(10)]++;
        }
        System.out.println("  10 万次的取值分布：" + Arrays.toString(counts));
        System.out.println("  10 出现过吗？没有。bound 本身永远取不到。");

        System.out.println("\nnextInt(origin, bound)  [origin, bound)（JDK 17 起 Random 也有了）");
        System.out.println("  nextInt(10, 20) 取 10 次：" + Arrays.toString(new Random(1).ints(10, 10, 20).toArray()));

        System.out.println("\n所以「随机取 1 ~ 100」要这么写（三种都对）：");
        Random r3 = new Random(7);
        System.out.println("  r.nextInt(100) + 1     -> " + (r3.nextInt(100) + 1) + "   最常见");
        System.out.println("  r.nextInt(1, 101)      -> " + r3.nextInt(1, 101) + "   JDK 17+，意图更清楚");
        System.out.println("  通用公式：min + r.nextInt(max - min + 1)  取 [min, max] 闭区间");
        Random r4 = new Random(3);
        System.out.println("  取 [5, 8] 十次：" + Arrays.toString(
                IntStream.range(0, 10).map(i -> 5 + r4.nextInt(8 - 5 + 1)).toArray()));
        System.out.println("  （这里刻意复用同一个 r4。如果在循环里 new Random(固定种子)，");
        System.out.println("   每次都从同一个起点开始，十次会拿到十个一样的值 —— 见 s04_random_traps）");

        System.out.println("\n参数校验：bound 必须是正数");
        for (int bad : new int[]{0, -5}) {
            try {
                r.nextInt(bad);
            } catch (IllegalArgumentException e) {
                System.out.println("  nextInt(" + bad + ") -> IllegalArgumentException: " + e.getMessage());
            }
        }
        System.out.println("  所以用变量当 bound 时要先判断：集合为空时 nextInt(list.size()) 会直接抛异常。");
    }

    // ------------------------------------------------------- 其他 nextXxx
    private static void otherNextMethods() {
        System.out.println("\n=== 4. 其他 nextXxx ===");
        Random r = new Random(2026);

        System.out.println("  nextLong()     = " + r.nextLong() + "   （全 long 范围）");
        System.out.println("  nextDouble()   = " + r.nextDouble() + "   （[0.0, 1.0)）");
        System.out.println("  nextFloat()    = " + r.nextFloat() + "   （[0.0f, 1.0f)）");
        System.out.println("  nextBoolean()  = " + r.nextBoolean());
        System.out.println("  nextGaussian() = " + r.nextGaussian() + "   （正态分布，均值 0 标准差 1）");

        byte[] bytes = new byte[8];
        r.nextBytes(bytes);
        System.out.println("  nextBytes(byte[8]) -> " + Arrays.toString(bytes));
        System.out.println("    nextBytes 是填充传入的数组，不返回新数组。常用于生成随机二进制数据。");

        System.out.println("\nnextBoolean 的分布（10 万次）：");
        Random r2 = new Random(2026);
        int t = 0;
        for (int i = 0; i < 100_000; i++) {
            if (r2.nextBoolean()) t++;
        }
        System.out.println("  true  " + t + " 次，false " + (100_000 - t) + " 次");

        System.out.println("\n想要「30% 概率为 true」怎么写：");
        Random r3 = new Random(2026);
        int hit = 0;
        for (int i = 0; i < 100_000; i++) {
            if (r3.nextDouble() < 0.3) hit++;      // 注意是 <，不是 <=
        }
        System.out.printf("  nextDouble() < 0.3  命中率 %.2f%%%n", hit * 100.0 / 100_000);
        System.out.println("  用 < 而不是 <=：nextDouble 是 [0,1)，用 < 0.3 恰好是 30% 的区间长度。");
        System.out.println("  整数版等价写法：nextInt(100) < 30（概率是整数百分比时更快、更准）");
        Random r4 = new Random(2026);
        int hit2 = 0;
        for (int i = 0; i < 100_000; i++) {
            if (r4.nextInt(100) < 30) hit2++;
        }
        System.out.printf("  nextInt(100) < 30   命中率 %.2f%%%n", hit2 * 100.0 / 100_000);
    }

    // ------------------------------------------------------------ 正态分布
    private static void gaussian() {
        System.out.println("\n=== 5. nextGaussian：不是所有随机都该是均匀分布 ===");
        System.out.println("nextInt / nextDouble 给的是【均匀分布】，每个值机会相同。");
        System.out.println("nextGaussian 给的是【标准正态分布】，中间密两边疏。");
        System.out.println();
        System.out.println("要换成指定均值 μ 和标准差 σ：μ + σ * nextGaussian()");
        System.out.println();

        Random r = new Random(100);
        double mu = 170, sigma = 7;      // 模拟身高分布
        int[] hist = new int[11];        // 145 ~ 195，每 5cm 一档
        int n = 20_000;
        for (int i = 0; i < n; i++) {
            double h = mu + sigma * r.nextGaussian();
            int bucket = Math.clamp((int) ((h - 145) / 5), 0, 10);
            hist[bucket]++;
        }
        System.out.println("模拟 " + n + " 个人的身高（μ=170, σ=7），每 5cm 一档：");
        for (int i = 0; i < hist.length; i++) {
            int lo = 145 + i * 5;
            System.out.printf("  %3d-%3d cm %5d  %s%n", lo, lo + 5, hist[i],
                    "*".repeat(hist[i] * 60 / n));
        }
        System.out.println("  （首尾两档用 Math.clamp 兜住了区间外的极端值，所以不会漏数据）");
        System.out.println("\n对比均匀分布（同样 2 万个点，平均撒在 145~200 的 11 档里）：");
        Random r2 = new Random(100);
        int[] flat = new int[11];
        for (int i = 0; i < n; i++) {
            flat[r2.nextInt(11)]++;
        }
        for (int i = 0; i < flat.length; i++) {
            int lo = 145 + i * 5;
            System.out.printf("  %3d-%3d cm %5d  %s%n", lo, lo + 5, flat[i],
                    "*".repeat(flat[i] * 60 / n));
        }
        System.out.println("\n实际用途：模拟压测延迟、生成仿真测试数据、给推荐分数加噪声、");
        System.out.println("蒙特卡洛模拟。凡是「真实世界的量」，大多更接近正态而不是均匀。");
    }

    // ---------------------------------------------------------- 流式 API
    private static void streamApi() {
        System.out.println("\n=== 6. 流式 API（JDK 8 起）：批量生成随机数最方便 ===");
        Random r = new Random(5);

        System.out.println("  ints(5)              " + Arrays.toString(new Random(5).ints(5).toArray()));
        System.out.println("  ints(5, 1, 7)        " + Arrays.toString(new Random(5).ints(5, 1, 7).toArray())
                + "   模拟 5 次掷骰子");
        System.out.println("  doubles(3)           " + Arrays.toString(new Random(5).doubles(3).toArray()));
        System.out.println("  longs(3, 0, 100)     " + Arrays.toString(new Random(5).longs(3, 0, 100).toArray()));

        System.out.println("\n统计 100 万次掷骰子的结果：");
        new Random(5).ints(1_000_000, 1, 7)
                .boxed()
                .collect(java.util.stream.Collectors.groupingBy(
                        i -> i, java.util.TreeMap::new, java.util.stream.Collectors.counting()))
                .forEach((k, v) -> System.out.println("  " + k + " 点 : " + v + " 次"));

        System.out.println("\n不重复的随机数要用 distinct，但要注意流可能永远取不满：");
        int[] unique = r.ints(0, 10).distinct().limit(10).toArray();
        System.out.println("  从 [0,10) 取 10 个不重复的 : " + Arrays.toString(unique));
        System.out.println("  如果写 ints(0, 10).distinct().limit(11) 会【死循环】——");
        System.out.println("  区间里只有 10 个不同的值，第 11 个永远等不到。");
        System.out.println("  安全做法：要不重复就「生成全集再洗牌取前 n 个」，见 s04_random_traps/RandomTrapsDemo 坑 6。");

        System.out.println("\n注意 ints(n) 和 ints(a, b) 的含义区别：");
        System.out.println("  ints(5)        -> 5 个数，范围是全 int");
        System.out.println("  ints(5, 10)    -> 【无限流】，范围 [5, 10)   <- 两个参数是 origin/bound！");
        System.out.println("  ints(5, 0, 10) -> 5 个数，范围 [0, 10)");
        System.out.println("  所以 new Random().ints(5, 10).toArray() 会 OOM。少写一个参数的代价很大。");
    }

    // ------------------------------------------------------------ 原理
    private static void howItWorks() {
        System.out.println("\n=== 7. 原理：48 位线性同余（LCG） ===");
        System.out.println("Random 内部只有一个 48 位的状态 seed，每次调用做一次迭代：");
        System.out.println("  seed = (seed * 0x5DEECE66D + 0xB) & ((1 << 48) - 1)");
        System.out.println("然后取状态的高位作为随机数（低位的随机性差，所以不取低位）。");
        System.out.println();

        System.out.println("手动复现 nextInt() 验证一下这个公式：");
        long seed = (42L ^ 0x5DEECE66DL) & ((1L << 48) - 1);   // 构造函数做的 scramble
        seed = (seed * 0x5DEECE66DL + 0xBL) & ((1L << 48) - 1);
        int manual = (int) (seed >>> (48 - 32));
        System.out.println("  手算 Random(42).nextInt() = " + manual);
        System.out.println("  实际 Random(42).nextInt() = " + new Random(42).nextInt());
        System.out.println("  一致：" + (manual == new Random(42).nextInt()));

        System.out.println("\n由此可以推出三个重要结论：");
        System.out.println("  1 状态只有 48 位，周期是 2^48 ≈ 2.8e14。生成到这个量级会开始重复。");
        System.out.println("  2 知道【任意一次】nextInt() 的完整输出，就能反推出整个 48 位状态，");
        System.out.println("    从而预测之后的所有输出。所以它完全不能用于安全场景。");
        System.out.println("  3 nextLong() 是拼两个 32 位结果，所以 long 的取值只有 2^48 种，");
        System.out.println("    不是 2^64 种。拿它当全局唯一 ID 的随机部分是不够的。");

        System.out.println("\n顺带：setSeed 可以重置状态，相当于「回到起点」");
        Random r = new Random(1);
        System.out.println("  第一次 nextInt(100) : " + r.nextInt(100));
        System.out.println("  第二次 nextInt(100) : " + r.nextInt(100));
        r.setSeed(1);
        System.out.println("  setSeed(1) 之后     : " + r.nextInt(100) + "   <- 又回到第一个值");
    }

    // ---------------------------------------------------- 数组随机打乱入门
    private static void shuffleArrayBasics() {
        System.out.println("\n=== 8. 最常用的三件小事 ===");
        Random r = new Random(9);

        System.out.println("从数组/集合里随机取一个：");
        String[] prizes = {"一等奖", "二等奖", "三等奖", "谢谢参与"};
        System.out.println("  prizes[r.nextInt(prizes.length)] = " + prizes[r.nextInt(prizes.length)]);
        var list = java.util.List.of("A", "B", "C");
        System.out.println("  list.get(r.nextInt(list.size())) = " + list.get(r.nextInt(list.size())));
        System.out.println("  别忘了先判空：空集合上 nextInt(0) 会抛 IllegalArgumentException");

        System.out.println("\n随机取一个枚举值：");
        System.out.println("  Status 的全部值 : " + Arrays.toString(Status.values()));
        Status[] all = Status.values();
        System.out.println("  随机一个        : " + all[r.nextInt(all.length)]);
        System.out.println("  注意 values() 每次调用都会【复制一份数组】，热点代码里要缓存成静态常量。");

        System.out.println("\n打乱一个列表：");
        var mutable = new java.util.ArrayList<>(java.util.List.of(1, 2, 3, 4, 5, 6, 7, 8));
        System.out.println("  原始        : " + mutable);
        java.util.Collections.shuffle(mutable, new Random(9));
        System.out.println("  shuffle 之后 : " + mutable);
        System.out.println("  传入 Random 参数可以让打乱结果可复现（测试友好）；");
        System.out.println("  不传参数的 shuffle(list) 内部用的是一个共享的 Random。");
        System.out.println("  别对 List.of(...) 直接 shuffle —— 不可变列表会抛 UnsupportedOperationException。");
    }

    enum Status { CREATED, PAID, SHIPPED, DONE, CANCELLED }
}
