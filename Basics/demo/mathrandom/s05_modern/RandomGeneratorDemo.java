import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.SplittableRandom;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.atomic.LongAdder;
import java.util.random.RandomGenerator;
import java.util.random.RandomGeneratorFactory;
import java.util.stream.Collectors;

/**
 * JDK 17 引入的 RandomGenerator 体系，以及 ThreadLocalRandom / SplittableRandom 的分工。
 * <p>
 * JEP 356 把「随机数生成器」抽象成了接口，Random / SecureRandom / ThreadLocalRandom /
 * SplittableRandom 全都变成了它的实现，还新增了一批现代算法。
 */
public class RandomGeneratorDemo {

    public static void main(String[] args) throws Exception {
        theInterface();
        listAlgorithms();
        chooseByProperty();
        threadLocalRandom();
        splittableRandom();
        concurrentBenchmark();
        qualityComparison();
        migrationGuide();
    }

    // ------------------------------------------------------------ 接口体系
    private static void theInterface() {
        System.out.println("=== 1. RandomGenerator 接口（JDK 17，JEP 356） ===");
        System.out.println("继承关系：");
        System.out.println("  RandomGenerator");
        System.out.println("    ├── StreamableGenerator");
        System.out.println("    │     ├── SplittableGenerator   （可分裂，适合 fork/join）");
        System.out.println("    │     ├── JumpableGenerator     （可跳跃到序列远处）");
        System.out.println("    │     └── LeapableGenerator");
        System.out.println("    └── ArbitrarilyJumpableGenerator");
        System.out.println();
        System.out.println("老类都被改造成了实现：");
        for (Class<?> c : List.of(Random.class, ThreadLocalRandom.class,
                SplittableRandom.class, java.security.SecureRandom.class)) {
            System.out.println("  " + String.format("%-22s", c.getSimpleName())
                    + " implements RandomGenerator : " + RandomGenerator.class.isAssignableFrom(c));
        }

        System.out.println("\n好处：代码可以面向接口写，随机源变成可替换的依赖");
        System.out.println("  void shuffle(RandomGenerator rng) { ... }");
        System.out.println("  生产传 ThreadLocalRandom.current()，测试传 new Random(42)，");
        System.out.println("  安全场景传 SecureRandom，一行不用改。");
        System.out.println();
        demoPolymorphism(new Random(42));
        demoPolymorphism(ThreadLocalRandom.current());
        demoPolymorphism(new SplittableRandom(42));
        demoPolymorphism(RandomGenerator.of("L64X128MixRandom"));
    }

    private static void demoPolymorphism(RandomGenerator rng) {
        System.out.printf("  %-28s nextInt(1, 7) 五次 : %s%n",
                rng.getClass().getSimpleName(),
                Arrays.toString(rng.ints(5, 1, 7).toArray()));
    }

    // ------------------------------------------------------------ 算法清单
    private static void listAlgorithms() {
        System.out.println("\n=== 2. 本机可用的所有算法 ===");
        System.out.printf("  %-22s %-10s %-10s %-8s %s%n",
                "算法", "状态位数", "周期", "可分裂", "可跳跃");
        System.out.println("  " + "-".repeat(66));
        RandomGeneratorFactory.all()
                .sorted(java.util.Comparator.comparing(RandomGeneratorFactory::name))
                .forEach(f -> System.out.printf("  %-22s %-10d %-10s %-8s %s%n",
                        f.name(), f.stateBits(),
                        shortPeriod(f.period()),
                        f.isSplittable() ? "是" : "",
                        f.isJumpable() ? "是" : ""));

        System.out.println("\n怎么读这张表：");
        System.out.println("  SecureRandom 的周期显示「未知」—— 它的熵来自操作系统，不是固定算法序列。");
        System.out.println("  Random 的状态只有 48 位，周期 2^48 ≈ 2.8e14。");
        System.out.println("  现代算法（L64X128、Xoshiro256 等）状态 128~1024 位，周期天文数字。");
        System.out.println("  周期短会怎样：生成的量接近周期时，序列开始重复，统计性质失真。");
        System.out.println("  一台机器每秒摇 1 亿个随机数，2^48 大约 32 天就用完了。");
    }

    private static String shortPeriod(java.math.BigInteger p) {
        if (java.math.BigInteger.ZERO.equals(p)) {
            return "未知";          // 规范约定：无法确定周期时返回 0（SecureRandom 就是这种）
        }
        if (p.bitLength() > 20) {
            return "约 2^" + (p.bitLength() - 1);
        }
        return p.toString();
    }

    // -------------------------------------------------------- 按特性选算法
    private static void chooseByProperty() {
        System.out.println("\n=== 3. 按名字或按特性获取实例 ===");

        System.out.println("按名字（最常用）：");
        RandomGenerator g1 = RandomGenerator.of("L64X128MixRandom");
        System.out.println("  RandomGenerator.of(\"L64X128MixRandom\") -> " + g1.getClass().getSimpleName());
        System.out.println("  前 5 个 int(0,100) : " + Arrays.toString(g1.ints(5, 0, 100).toArray()));

        System.out.println("\n要可复现就通过 Factory 带种子创建：");
        RandomGeneratorFactory<RandomGenerator> f = RandomGeneratorFactory.of("L64X128MixRandom");
        System.out.println("  create(42) 第一次 : " + Arrays.toString(f.create(42).ints(5, 0, 100).toArray()));
        System.out.println("  create(42) 第二次 : " + Arrays.toString(f.create(42).ints(5, 0, 100).toArray()));

        System.out.println("\n按特性筛选（比如「我要一个可分裂的」）：");
        String splittable = RandomGeneratorFactory.all()
                .filter(RandomGeneratorFactory::isSplittable)
                .map(RandomGeneratorFactory::name)
                .sorted()
                .collect(Collectors.joining(", "));
        System.out.println("  可分裂的算法 : " + splittable);

        System.out.println("\n默认算法（不指定时 JDK 用哪个）：");
        RandomGenerator def = RandomGenerator.getDefault();
        System.out.println("  RandomGenerator.getDefault() -> " + def.getClass().getSimpleName());
        System.out.println("  JDK 17+ 的默认是 L32X64MixRandom，比老 Random 的 48 位 LCG 强得多。");
        System.out.println("  注意：getDefault() 不保证跨版本稳定，要固定算法就显式写名字。");

        System.out.println("\n不存在的算法会抛异常：");
        try {
            RandomGenerator.of("NotARealAlgorithm");
        } catch (IllegalArgumentException e) {
            System.out.println("  RandomGenerator.of(\"NotARealAlgorithm\") -> IllegalArgumentException");
        }
    }

    // ------------------------------------------------------ ThreadLocalRandom
    private static void threadLocalRandom() {
        System.out.println("\n=== 4. ThreadLocalRandom：并发场景的默认选择 ===");
        System.out.println("它为每个线程维护独立的状态，所以【不需要任何同步】。");
        System.out.println();
        System.out.println("  用法固定是 ThreadLocalRandom.current().nextXxx()");
        System.out.println("    nextInt(100)       = " + ThreadLocalRandom.current().nextInt(100));
        System.out.println("    nextInt(10, 20)    = " + ThreadLocalRandom.current().nextInt(10, 20) + "   （区间版，Random 直到 JDK 17 才有）");
        System.out.println("    nextDouble(1, 2)   = " + ThreadLocalRandom.current().nextDouble(1, 2));
        System.out.println("    nextLong(1000)     = " + ThreadLocalRandom.current().nextLong(1000));

        System.out.println("\n三条使用约束：");
        System.out.println("  1 不要把 current() 的返回值存到字段里或传给别的线程");
        System.out.println("  2 setSeed 会抛 UnsupportedOperationException，没法做可复现测试");
        System.out.println("  3 它不是加密安全的，不能用于 token");

        System.out.println("\n为什么 current() 不需要同步也不重复：");
        System.out.println("  状态存在 Thread 对象的 threadLocalRandomSeed 字段里（用 Unsafe 直接读写），");
        System.out.println("  线程首次调用时用一个全局 CAS 的 probe 初始化，所以每个线程起点不同。");
        System.out.println("  没有锁、没有 CAS、没有 ThreadLocal 的 map 查找，所以很快。");

        System.out.println("\n实测：同一线程内两次 current() 是同一个对象");
        System.out.println("  current() == current() ? "
                + (ThreadLocalRandom.current() == ThreadLocalRandom.current()));
    }

    // ------------------------------------------------------ SplittableRandom
    private static void splittableRandom() {
        System.out.println("\n=== 5. SplittableRandom：并行任务里「分裂」出独立随机源 ===");
        System.out.println("问题：并行跑 8 个子任务，每个都要随机数。");
        System.out.println("  共享一个 Random     -> 有竞争");
        System.out.println("  各 new Random()     -> 没法复现，而且独立性无保证");
        System.out.println("  SplittableRandom    -> split() 出互相独立的子生成器，整体可复现");
        System.out.println();

        SplittableRandom root = new SplittableRandom(2026);
        System.out.println("  从同一个根（种子 2026）分裂出 4 个子生成器：");
        for (int i = 0; i < 4; i++) {
            SplittableRandom child = root.split();
            System.out.println("    子 " + i + " : " + Arrays.toString(child.ints(6, 0, 100).toArray()));
        }

        System.out.println("\n  再来一次，根种子还是 2026：");
        SplittableRandom root2 = new SplittableRandom(2026);
        for (int i = 0; i < 4; i++) {
            SplittableRandom child = root2.split();
            System.out.println("    子 " + i + " : " + Arrays.toString(child.ints(6, 0, 100).toArray()));
        }
        System.out.println("  完全一致 —— 并行计算也能复现，这是 SplittableRandom 的核心价值。");

        System.out.println("\n配合流的并行化：splits() 直接给出一串子生成器");
        System.out.println("  " + new SplittableRandom(1).splits(3)
                .map(s -> Arrays.toString(s.ints(3, 0, 10).toArray()))
                .collect(Collectors.joining("  ")));

        System.out.println("\n注意：SplittableRandom 本身【不是线程安全的】。");
        System.out.println("  一个实例只能给一个线程用，要多线程就 split() 出多个。");
        System.out.println("  这跟 Random（线程安全但有竞争）正好相反。");

        System.out.println("\n典型用法：");
        System.out.println("  var root = new SplittableRandom(seed);");
        System.out.println("  IntStream.range(0, n).parallel().forEach(i -> {");
        System.out.println("      var local = root.split();      // 注意：root.split() 本身不是线程安全的");
        System.out.println("      ...");
        System.out.println("  });");
        System.out.println("  更安全的写法是先在主线程 split 好 n 个，再分发下去。");
    }

    // ------------------------------------------------------------ 并发性能
    private static void concurrentBenchmark() throws Exception {
        System.out.println("\n=== 6. 并发性能横评 ===");
        int threads = Runtime.getRuntime().availableProcessors();
        int perThread = 3_000_000;
        System.out.println("  " + threads + " 个线程，每个生成 " + perThread + " 个 nextInt(100)\n");

        Random shared = new Random();
        java.security.SecureRandom secure = new java.security.SecureRandom();
        SplittableRandom splitRoot = new SplittableRandom();

        record Case(String name, java.util.function.Supplier<RandomGenerator> perThreadSource) { }
        List<Case> cases = List.of(
                new Case("Math.random()（共享）", () -> null),
                new Case("共享的 Random", () -> shared),
                new Case("共享的 SecureRandom", () -> secure),
                new Case("ThreadLocalRandom", ThreadLocalRandom::current),
                new Case("SplittableRandom.split()", splitRoot::split),
                new Case("每线程一个 L64X128Mix", () -> RandomGenerator.of("L64X128MixRandom"))
        );

        for (Case c : cases) {
            long ms = runConcurrent(threads, perThread, c.perThreadSource());
            System.out.printf("  %-28s %6d ms%n", c.name(), ms);
        }
        System.out.println("\n  数字每次跑都会变，看相对关系：");
        System.out.println("    共享 Random 和 Math.random() 因为 CAS 竞争，随线程数增加会急剧变慢");
        System.out.println("    ThreadLocalRandom / SplittableRandom / 每线程独立实例 基本线性扩展");
        System.out.println("    SecureRandom 最慢，但如前所述，安全场景不该拿性能当理由");
    }

    private static long runConcurrent(int threads, int perThread,
                                      java.util.function.Supplier<RandomGenerator> source) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            once(pool, threads, 50_000, source);        // 预热
            long start = System.nanoTime();
            once(pool, threads, perThread, source);
            return (System.nanoTime() - start) / 1_000_000;
        }
    }

    private static void once(ExecutorService pool, int threads, int times,
                             java.util.function.Supplier<RandomGenerator> source) throws Exception {
        CountDownLatch latch = new CountDownLatch(threads);
        LongAdder sink = new LongAdder();
        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                RandomGenerator rng = source.get();     // null 表示用 Math.random()
                long local = 0;
                for (int i = 0; i < times; i++) {
                    local += rng == null ? (int) (Math.random() * 100) : rng.nextInt(100);
                }
                sink.add(local);
                latch.countDown();
            });
        }
        latch.await();
    }

    // ------------------------------------------------------------ 质量对比
    private static void qualityComparison() {
        System.out.println("\n=== 7. 随机性质量：一个简单的可视检验 ===");
        System.out.println("用蒙特卡洛法估算 π：在单位正方形里撒点，落在 1/4 圆内的比例 × 4 ≈ π");
        System.out.println("算法越好，收敛越稳。（这个检验很弱，只能看出明显的问题）\n");

        int n = 10_000_000;
        for (String algo : List.of("Random", "L32X64MixRandom", "L64X128MixRandom", "Xoshiro256PlusPlus")) {
            RandomGenerator rng = "Random".equals(algo) ? new Random(42)
                    : RandomGeneratorFactory.of(algo).create(42);
            long inside = 0;
            for (int i = 0; i < n; i++) {
                double x = rng.nextDouble();
                double y = rng.nextDouble();
                if (x * x + y * y <= 1.0) inside++;
            }
            double pi = 4.0 * inside / n;
            System.out.printf("  %-20s π ≈ %.6f   误差 %.6f%n", algo, pi, Math.abs(pi - Math.PI));
        }
        System.out.println("\n  都很接近，说明老 Random 在这种粗检验下够用。");
        System.out.println("  它的问题在更严格的统计检验（TestU01 的 BigCrush）和长序列上，");
        System.out.println("  以及 48 位状态带来的周期限制。");
        System.out.println();
        System.out.println("  一个老 Random 能看出问题的地方：连续取两个 nextInt(2) 的联合分布");
        System.out.println("  （LCG 的点会落在格子上，高维分布有结构）。");
        System.out.println("  日常业务感知不到，科学计算和大规模模拟要在意。");
    }

    // ------------------------------------------------------------ 迁移建议
    private static void migrationGuide() {
        System.out.println("\n=== 8. 实际项目怎么选 ===");
        System.out.println("  Web 后端业务随机（分流、退避、打散）");
        System.out.println("    -> ThreadLocalRandom.current()");
        System.out.println();
        System.out.println("  需要可复现（单测、压测数据、游戏种子）");
        System.out.println("    -> new Random(seed) 或 RandomGeneratorFactory.of(\"L64X128MixRandom\").create(seed)");
        System.out.println("       后者质量更好，且算法名写死了就不会随 JDK 版本漂移");
        System.out.println();
        System.out.println("  并行计算、fork/join、parallelStream 里要随机");
        System.out.println("    -> SplittableRandom，主线程 split 好再分发");
        System.out.println();
        System.out.println("  安全相关");
        System.out.println("    -> SecureRandom，没有替代品");
        System.out.println();
        System.out.println("  写库/框架，把随机源开放给调用方");
        System.out.println("    -> 参数类型声明为 RandomGenerator（JDK 17+）");
        System.out.println("       JDK 8~16 的项目只能用 Random 当参数类型");
        System.out.println();
        System.out.println("代码迁移基本是零成本的，因为 Random implements RandomGenerator：");
        System.out.println("  void pick(Random r)             // 旧签名");
        System.out.println("  void pick(RandomGenerator r)    // 新签名，老调用方传 Random 依然编译通过");
    }
}
