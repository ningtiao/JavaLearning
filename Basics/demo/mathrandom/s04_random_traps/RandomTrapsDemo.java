import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Random 的六个典型陷阱，每个都附复现代码。
 */
public class RandomTrapsDemo {

    public static void main(String[] args) throws Exception {
        trap1NewRandomInLoop();
        trap2SameSeedAcrossInstances();
        trap3ModuloBias();
        trap4SharedAcrossThreads();
        trap5BoundOffByOne();
        trap6DuplicatesAreNormal();
        summary();
    }

    // -------------------------------------------- 坑 1：循环里 new Random
    private static void trap1NewRandomInLoop() {
        System.out.println("=== 坑 1：在循环里 new Random() ===");

        System.out.println("固定种子版本（必然全一样）：");
        int[] fixed = new int[10];
        for (int i = 0; i < 10; i++) {
            fixed[i] = new Random(42).nextInt(100);     // 每次都从头开始
        }
        System.out.println("  " + Arrays.toString(fixed) + "   <- 十个一模一样");

        System.out.println("\n不带种子的版本在新 JDK 上看着没问题：");
        int[] noSeed = new int[10];
        for (int i = 0; i < 10; i++) {
            noSeed[i] = new Random().nextInt(100);
        }
        System.out.println("  " + Arrays.toString(noSeed));
        System.out.println("  JDK 8 之后 new Random() 用 seedUniquifier（一个 CAS 递增的魔数）参与种子计算，");
        System.out.println("  所以同一毫秒创建多个实例也不会重复。");

        System.out.println("\n但下面这个写法在任何版本上都会出事：");
        int[] byTime = new int[10];
        for (int i = 0; i < 10; i++) {
            byTime[i] = new Random(System.currentTimeMillis()).nextInt(100);
        }
        System.out.println("  new Random(System.currentTimeMillis()) 十次 : " + Arrays.toString(byTime));
        long distinct = Arrays.stream(byTime).distinct().count();
        System.out.println("  其中只有 " + distinct + " 个不同的值 —— 循环跑完还在同一毫秒内，种子就是同一个");

        System.out.println("\n另外，就算结果没问题，循环里 new 也是浪费：");
        long t1 = System.nanoTime();
        long s1 = 0;
        for (int i = 0; i < 1_000_000; i++) {
            s1 += new Random().nextInt(100);
        }
        long d1 = (System.nanoTime() - t1) / 1_000_000;

        Random reused = new Random();
        long t2 = System.nanoTime();
        long s2 = 0;
        for (int i = 0; i < 1_000_000; i++) {
            s2 += reused.nextInt(100);
        }
        long d2 = (System.nanoTime() - t2) / 1_000_000;

        System.out.println("  100 万次，每次 new      : " + d1 + " ms");
        System.out.println("  100 万次，复用一个实例  : " + d2 + " ms");
        System.out.println("  （数字每次跑都不同，看量级差异就行）");

        System.out.println("\n正确做法：Random 实例应该是【长期持有】的");
        System.out.println("  private static final Random RANDOM = new Random();   // 工具类里");
        System.out.println("  或者直接用 ThreadLocalRandom.current()，它本身就是每线程一个、复用的");
    }

    // ---------------------------------------- 坑 2：多实例撞种子
    private static void trap2SameSeedAcrossInstances() {
        System.out.println("\n=== 坑 2：多个服务实例撞种子 ===");
        System.out.println("场景：订单号 = 时间戳 + 4 位随机数，用 new Random(当前秒) 生成随机部分。");
        System.out.println("单机测试完全正常，上线部署 3 台机器后开始出现重复订单号。\n");

        long sameSecond = 1764000000L;     // 三台机器在同一秒启动/调用
        for (int node = 1; node <= 3; node++) {
            Random r = new Random(sameSecond);
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < 5; i++) {
                sb.append(String.format("%04d ", r.nextInt(10000)));
            }
            System.out.println("  机器 " + node + " 生成的序列 : " + sb);
        }
        System.out.println("\n  三台机器完全一致。因为「种子」里没有任何区分机器的信息。");

        System.out.println("\n修法有三个层次：");
        System.out.println("  1 别自己拼种子，用 ThreadLocalRandom / SecureRandom（种子由 JDK 保证唯一）");
        System.out.println("  2 唯一 ID 的正解是 UUID 或雪花算法（含机器 ID），不是随机数");
        System.out.println("    UUID.randomUUID() = " + java.util.UUID.randomUUID() + "   （内部用 SecureRandom）");
        System.out.println("  3 真要自己做，种子里必须含机器标识 + 进程 ID + 纳秒时间");

        System.out.println("\n再量化一下「4 位随机数」的碰撞概率（生日问题）：");
        for (int n : new int[]{10, 50, 100, 200}) {
            System.out.printf("  在 10000 个值里随机取 %3d 次，至少有一对重复的概率 ≈ %.1f%%%n",
                    n, collisionProbability(10000, n) * 100);
        }
        System.out.println("  只要 118 个订单就有 50% 概率撞上。随机数不等于唯一。");
    }

    /** 生日问题：从 space 个值里取 n 次，至少一次重复的概率 */
    private static double collisionProbability(int space, int n) {
        double noCollision = 1.0;
        for (int i = 0; i < n; i++) {
            noCollision *= (double) (space - i) / space;
        }
        return 1 - noCollision;
    }

    // ------------------------------------------------- 坑 3：取模偏差
    private static void trap3ModuloBias() {
        System.out.println("\n=== 坑 3：自己用 % 缩小范围会产生分布偏差 ===");
        System.out.println("写法 A  Math.abs(r.nextInt()) % n     <- 有偏差，而且可能返回负数");
        System.out.println("写法 B  r.nextInt(n)                  <- JDK 内部做了拒绝采样，无偏");
        System.out.println();
        System.out.println("偏差从哪来：int 一共 2^32 个值，如果 n 不能整除 2^32，");
        System.out.println("那么余数小的那几个桶会多分到一个值。\n");

        System.out.println("用一个放大的例子看清楚：假设随机源只产生 [0, 10) 的 10 个值，要映射到 3 个桶");
        int[] toy = new int[3];
        for (int v = 0; v < 10; v++) {
            toy[v % 3]++;
        }
        System.out.println("  v % 3 的分布 : " + Arrays.toString(toy) + "   <- 桶 0 多一个（0,3,6,9 四个值）");
        System.out.println("  桶 0 的概率是 4/10 = 40%，桶 1、2 各 30%。偏差 10 个百分点。");

        System.out.println("真实的 int 范围下，n 很小时偏差小到测不出来（比如 n=100 时偏差约 2^-25）。");
        System.out.println("但 n 一大就不一样了。取 n = 3 × 2^29 = " + (3 * (1 << 29)) + "：");
        int n = 3 * (1 << 29);
        System.out.println("  随机源是 nextInt() >>> 1，范围 [0, 2^31)，2^31 / n = "
                + String.format("%.4f", 2147483648.0 / n));
        System.out.println("  不是整数倍，于是余数 [0, 2^29) 能被命中【两次】，[2^29, n) 只能命中一次。");
        System.out.println("  按这个算，前一半区间 [0, n/2) 的理论概率是 62.5%，后一半 37.5%。\n");

        int[] half = new int[2];
        Random r = new Random(7);
        int rounds = 4_000_000;
        for (int i = 0; i < rounds; i++) {
            int v = (r.nextInt() >>> 1) % n;     // 取非负再取模
            half[v < n / 2 ? 0 : 1]++;
        }
        System.out.printf("  %% 取模法 : 前一半 %.2f%%，后一半 %.2f%%   <- 和 62.5/37.5 的理论值一致%n",
                half[0] * 100.0 / rounds, half[1] * 100.0 / rounds);
        int[] half2 = new int[2];
        Random r2 = new Random(7);
        for (int i = 0; i < rounds; i++) {
            int v = r2.nextInt(n);
            half2[v < n / 2 ? 0 : 1]++;
        }
        System.out.printf("  nextInt  : 前一半 %.2f%%，后一半 %.2f%%   <- 均匀%n",
                half2[0] * 100.0 / rounds, half2[1] * 100.0 / rounds);
        System.out.println();
        System.out.println("小 n 的偏差可以忽略，但有两件事不能忽略：");
        System.out.println("  1 Math.abs(r.nextInt()) % n 还有「返回负数」的问题（见 s02 的 abs 陷阱）");
        System.out.println("  2 你不会每次都去核算 n 和 2^31 的整除关系。用 nextInt(n) 一劳永逸。");

        System.out.println("\nnextInt(bound) 的实现（JDK 源码思路）：");
        System.out.println("  if ((bound & -bound) == bound)        // bound 是 2 的幂");
        System.out.println("      return (int)((bound * (long)next(31)) >> 31);");
        System.out.println("  int bits, val;");
        System.out.println("  do {");
        System.out.println("      bits = next(31);");
        System.out.println("      val  = bits % bound;");
        System.out.println("  } while (bits - val + (bound - 1) < 0);   // 落在尾巴上就重新摇");
        System.out.println();
        System.out.println("那个 do-while 就是「拒绝采样」：把会造成偏差的尾部区间丢掉重摇。");
        System.out.println("结论：永远用 nextInt(bound)，不要自己 % 。");

        System.out.println("\n还有一个更隐蔽的版本：用 nextInt() 的低位");
        System.out.println("  老的 LCG 低位随机性差。Java 的 Random 已经取高位规避了，");
        System.out.println("  但如果你自己写 r.nextInt() & 1 当硬币，在某些 LCG 实现上会得到交替序列。");
        Random r3 = new Random(1);
        StringBuilder bits = new StringBuilder();
        for (int i = 0; i < 20; i++) {
            bits.append(r3.nextInt() & 1);
        }
        System.out.println("  Java 的 r.nextInt() & 1 前 20 位 : " + bits + "   （看着正常，但没必要冒险）");
        System.out.println("  要硬币就用 nextBoolean()。");
    }

    // ------------------------------------------- 坑 4：多线程共享
    private static void trap4SharedAcrossThreads() throws Exception {
        System.out.println("\n=== 坑 4：多线程共享 Random 的两个层面 ===");

        System.out.println("第一层：Random 本身是线程安全的（内部是 AtomicLong + CAS），");
        System.out.println("        所以共享不会算错，但会有 CAS 竞争，吞吐下降。\n");

        int threads = 8;
        int perThread = 2_000_000;

        Random shared = new Random();
        long t1 = benchmark(threads, perThread, i -> shared.nextInt(100));
        long t2 = benchmark(threads, perThread, i -> ThreadLocalRandom.current().nextInt(100));

        System.out.println("  " + threads + " 线程 × " + perThread + " 次 nextInt(100)：");
        System.out.println("    共享一个 Random      : " + t1 + " ms");
        System.out.println("    ThreadLocalRandom    : " + t2 + " ms");
        System.out.println("    差距主要来自 CAS 失败重试。线程越多越明显。");

        System.out.println("\n第二层：ThreadLocalRandom 实例【不能跨线程传递】");
        System.out.println("  错误写法：");
        System.out.println("    Random r = ThreadLocalRandom.current();   // 在主线程拿到");
        System.out.println("    executor.submit(() -> r.nextInt(100));    // 在别的线程用  <- 错");
        System.out.println("  current() 返回的是【当前线程】的那个实例。传出去之后，");
        System.out.println("  多个线程共用同一个无锁实例，状态更新会互相覆盖，随机性被破坏。");
        System.out.println("  正确写法：在每个用到的地方现场调 ThreadLocalRandom.current()。");

        System.out.println("\n另外 ThreadLocalRandom.setSeed 直接抛异常，防止你破坏它的设计：");
        try {
            ThreadLocalRandom.current().setSeed(42);
        } catch (UnsupportedOperationException e) {
            System.out.println("    ThreadLocalRandom.current().setSeed(42) -> UnsupportedOperationException");
        }
        System.out.println("  所以需要可复现的测试时，别用 ThreadLocalRandom，");
        System.out.println("  把随机源抽象成一个可注入的参数（见本文件最后的建议）。");
    }

    private static long benchmark(int threads, int perThread, java.util.function.IntUnaryOperator gen)
            throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            // 预热
            runOnce(pool, threads, 10_000, gen);
            long start = System.nanoTime();
            runOnce(pool, threads, perThread, gen);
            return (System.nanoTime() - start) / 1_000_000;
        }
    }

    private static void runOnce(ExecutorService pool, int threads, int times,
                                java.util.function.IntUnaryOperator gen) throws Exception {
        CountDownLatch latch = new CountDownLatch(threads);
        AtomicInteger sink = new AtomicInteger();
        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                int local = 0;
                for (int i = 0; i < times; i++) {
                    local += gen.applyAsInt(i);
                }
                sink.addAndGet(local);
                latch.countDown();
            });
        }
        latch.await();
    }

    // -------------------------------------------- 坑 5：边界差一
    private static void trap5BoundOffByOne() {
        System.out.println("\n=== 坑 5：边界差一，而且不会报错 ===");

        String[] prizes = {"一等奖", "二等奖", "三等奖", "参与奖"};
        Random r = new Random(11);

        System.out.println("数组长度 " + prizes.length + "，下标合法范围 [0, 3]\n");

        System.out.println("写法 A  prizes[r.nextInt(prizes.length)]       正确");
        System.out.println("写法 B  prizes[r.nextInt(prizes.length - 1)]   少一个奖项永远抽不到");
        Set<String> hitA = new HashSet<>();
        Set<String> hitB = new HashSet<>();
        for (int i = 0; i < 100_000; i++) {
            hitA.add(prizes[r.nextInt(prizes.length)]);
            hitB.add(prizes[r.nextInt(prizes.length - 1)]);
        }
        System.out.println("  10 万次后，写法 A 抽到过 : " + hitA);
        System.out.println("  10 万次后，写法 B 抽到过 : " + hitB + "   <- 少了「参与奖」");

        System.out.println("\n写法 C  prizes[r.nextInt(prizes.length + 1)]   偶尔越界");
        int oob = 0;
        for (int i = 0; i < 100_000; i++) {
            try {
                String ignored = prizes[r.nextInt(prizes.length + 1)];
            } catch (ArrayIndexOutOfBoundsException e) {
                oob++;
            }
        }
        System.out.println("  10 万次里越界了 " + oob + " 次（约 1/5 的概率）");
        System.out.println("  这类 bug 在抽奖、灰度分流、A/B 分桶里特别常见：");
        System.out.println("  线上 80% 的请求正常，20% 报 500，日志看着像随机故障。");

        System.out.println("\n记牢两条：");
        System.out.println("  nextInt(n)  给 [0, n)，正好覆盖长度为 n 的数组下标，不加不减");
        System.out.println("  要闭区间 [a, b] 就写 nextInt(a, b + 1) 或 a + nextInt(b - a + 1)");

        System.out.println("\n另一个边界：nextInt(origin, bound) 要求 origin < bound");
        try {
            new Random().nextInt(5, 5);
        } catch (IllegalArgumentException e) {
            System.out.println("  nextInt(5, 5) -> IllegalArgumentException: " + e.getMessage());
        }
        System.out.println("  所以「随机取 [a, b] 且 a 可能等于 b」的代码要先判断相等。");
    }

    // --------------------------------------- 坑 6：以为随机就不重复
    private static void trap6DuplicatesAreNormal() {
        System.out.println("\n=== 坑 6：把「随机」当成「不重复」 ===");

        Random r = new Random(2026);
        System.out.println("从 [1, 100] 里随机取 20 次：");
        int[] picked = new int[20];
        for (int i = 0; i < 20; i++) {
            picked[i] = r.nextInt(100) + 1;
        }
        System.out.println("  " + Arrays.toString(picked));
        System.out.println("  不同的值有 " + Arrays.stream(picked).distinct().count() + " 个，重复是正常现象。");

        System.out.println("\n生日问题提醒：重复比直觉来得快得多");
        System.out.printf("  365 天里，%d 个人就有 %.0f%% 概率同生日%n", 23, collisionProbability(365, 23) * 100);
        System.out.printf("  100 万个值里，取 %d 次就有 %.0f%% 概率重复%n", 1178, collisionProbability(1_000_000, 1178) * 100);

        System.out.println("\n要「不重复」就不能靠多摇几次，必须换算法：");
        System.out.println("  方案 1  全集洗牌取前 n 个   —— 适合全集不大（抽奖、发牌、随机排序）");
        var pool = new java.util.ArrayList<Integer>();
        for (int i = 1; i <= 100; i++) pool.add(i);
        java.util.Collections.shuffle(pool, new Random(2026));
        System.out.println("          " + pool.subList(0, 20));
        System.out.println("  方案 2  Set 去重 + 循环补齐 —— 适合 n << 全集，否则后期命中率暴跌");
        Set<Integer> set = new java.util.LinkedHashSet<>();
        Random r2 = new Random(2026);
        int attempts = 0;
        while (set.size() < 20) {
            set.add(r2.nextInt(100) + 1);
            attempts++;
        }
        System.out.println("          " + set);
        System.out.println("          摇了 " + attempts + " 次才攒够 20 个不重复的");
        set.clear();
        r2 = new Random(2026);
        attempts = 0;
        while (set.size() < 95) {
            set.add(r2.nextInt(100) + 1);
            attempts++;
        }
        System.out.println("          要攒 95 个不重复的，摇了 " + attempts + " 次 —— 这就是方案 2 的上限");
        System.out.println("  方案 3  要全局唯一 -> UUID / 雪花 ID / 数据库序列，不要用随机数");
    }

    // ------------------------------------------------------------ 总结
    private static void summary() {
        System.out.println("\n=== 总结：六条规则 ===");
        System.out.println("  1 Random 实例要复用，别在循环或方法里 new");
        System.out.println("  2 自己拼种子（尤其用时间）= 自找麻烦；唯一 ID 用 UUID/雪花");
        System.out.println("  3 缩小范围用 nextInt(bound)，不要自己 %");
        System.out.println("  4 并发用 ThreadLocalRandom.current()，且不要把实例传给别的线程");
        System.out.println("  5 nextInt(n) 配长度为 n 的数组，不加不减");
        System.out.println("  6 随机 ≠ 不重复");
        System.out.println();
        System.out.println("写出可测试的随机代码：把随机源作为依赖传进来");
        System.out.println("  // 生产");
        System.out.println("  new Lottery(ThreadLocalRandom.current()::nextInt)");
        System.out.println("  // 测试");
        System.out.println("  new Lottery(bound -> 0)   // 永远返回第一个，断言变得确定");
        System.out.println();
        System.out.println("演示：同一段抽奖逻辑，注入不同的随机源");
        java.util.List<String> prizes = java.util.List.of("一等奖", "二等奖", "三等奖");
        System.out.println("  生产（真随机）   : " + draw(prizes, ThreadLocalRandom.current()::nextInt));
        System.out.println("  测试（固定第一个）: " + draw(prizes, bound -> 0));
        System.out.println("  测试（固定最后一个）: " + draw(prizes, bound -> bound - 1));
    }

    private static String draw(java.util.List<String> prizes, java.util.function.IntUnaryOperator rng) {
        return prizes.get(rng.applyAsInt(prizes.size()));
    }
}
