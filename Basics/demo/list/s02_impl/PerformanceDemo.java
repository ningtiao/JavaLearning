import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedList;
import java.util.List;
import java.util.Set;
import java.util.Vector;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;

/**
 * List 实现的性能横评。
 * <p>
 * A 部分：ArrayList / LinkedList / Vector 六个操作对比
 * B 部分：CopyOnWriteArrayList 的读写不对称
 * C 部分：频繁 contains 时该换 Set
 * D 部分：synchronizedList 包装的开销
 * <p>
 * 这不是严谨的 JMH 基准（JIT 预热简化了、没隔离 GC），**只看量级差异**，
 * 不要把具体毫秒数当固定值记。每项取 3 轮最好成绩。
 * <p>
 * 每一行用的元素个数 n 都标在操作名后面，三种实现用的是同一个 n，可以横向比。
 * 不同行之间的 n 不同，**不要纵向比**。
 */
public class PerformanceDemo {

    public static void main(String[] args) {
        System.out.println("=== List 性能横评 ===");
        System.out.println("JDK " + System.getProperty("java.version")
                + "，CPU 核数 " + Runtime.getRuntime().availableProcessors());
        System.out.println("每项取 3 轮最好成绩；小于 10 ms 的用 \u03bcs 显示\n");

        warmUp();

        partA();
        partB();
        partC();
        partD();
        complexityTable();
        conclusion();
    }

    // ================================================================ 公共设施
    private enum Impl {
        ARRAY("ArrayList", ArrayList::new),
        LINKED("LinkedList", LinkedList::new),
        VECTOR("Vector", Vector::new);

        final String name;
        final Supplier<List<Integer>> factory;

        Impl(String name, Supplier<List<Integer>> factory) {
            this.name = name;
            this.factory = factory;
        }
    }

    private static List<Integer> filled(Supplier<List<Integer>> factory, int n) {
        List<Integer> list = factory.get();
        for (int i = 0; i < n; i++) {
            list.add(i);
        }
        return list;
    }

    /** 防止计算结果被 JIT 当成死代码消除 */
    private static long blackhole;

    private static void warmUp() {
        for (int round = 0; round < 5; round++) {
            for (Impl impl : Impl.values()) {
                List<Integer> l = filled(impl.factory, 20_000);
                long s = 0;
                for (int v : l) {
                    s += v;
                }
                for (int i = 0; i < 1000; i++) {
                    s += l.get(i);
                }
                blackhole += s;
            }
        }
    }

    // =============================================================== A 部分
    /** 中文字符显示宽度算 2，这样表格才对得齐 */
    private static int width(String s) {
        int w = 0;
        for (char c : s.toCharArray()) {
            w += c > 0x2000 ? 2 : 1;
        }
        return w;
    }

    private static String padRight(String s, int target) {
        return s + " ".repeat(Math.max(1, target - width(s)));
    }

    private static String padLeft(String s, int target) {
        return " ".repeat(Math.max(1, target - width(s))) + s;
    }

    /** 小于 10 ms 的用微秒显示，否则精度全丢了 */
    private static String format(long nanos) {
        return nanos < 10_000_000L ? nanos / 1000 + " \u03bcs" : nanos / 1_000_000 + " ms";
    }

    private static final int LABEL_W = 30;
    private static final int COL_W = 12;

    private static void partA() {
        System.out.println("=== A. ArrayList / LinkedList / Vector ===");
        StringBuilder head = new StringBuilder(padRight("操作", LABEL_W));
        for (Impl impl : Impl.values()) {
            head.append(padLeft(impl.name, COL_W));
        }
        System.out.println(head);
        System.out.println("-".repeat(LABEL_W + COL_W * Impl.values().length));

        bench("尾部添加 add(e)   n=20万", 200_000, (f, n) -> {
            List<Integer> list = f.get();
            long start = System.nanoTime();
            for (int i = 0; i < n; i++) {
                list.add(i);
            }
            long cost = System.nanoTime() - start;
            blackhole += list.size();
            return cost;
        });

        bench("头部添加 add(0,e) n=2万", 20_000, (f, n) -> {
            List<Integer> list = f.get();
            long start = System.nanoTime();
            for (int i = 0; i < n; i++) {
                list.add(0, i);
            }
            long cost = System.nanoTime() - start;
            blackhole += list.size();
            return cost;
        });

        bench("下标读取 get(i)   n=2万", 20_000, (f, n) -> {
            List<Integer> list = filled(f, n);
            long start = System.nanoTime();
            long sum = 0;
            for (int i = 0; i < n; i++) {
                sum += list.get(i);
            }
            long cost = System.nanoTime() - start;
            blackhole += sum;
            return cost;
        });

        bench("增强 for 遍历     n=20万", 200_000, (f, n) -> {
            List<Integer> list = filled(f, n);
            long start = System.nanoTime();
            long sum = 0;
            for (int v : list) {
                sum += v;
            }
            long cost = System.nanoTime() - start;
            blackhole += sum;
            return cost;
        });

        bench("中间插入 add(n/2) n=1万", 10_000, (f, n) -> {
            List<Integer> list = filled(f, n);
            long start = System.nanoTime();
            for (int i = 0; i < n; i++) {
                list.add(list.size() / 2, i);
            }
            long cost = System.nanoTime() - start;
            blackhole += list.size();
            return cost;
        });

        bench("contains ×2000次  n=1万", 10_000, (f, n) -> {
            List<Integer> list = filled(f, n);
            Integer target = n - 1;             // 最坏情况：查最后一个
            long start = System.nanoTime();
            int hit = 0;
            for (int i = 0; i < 2000; i++) {
                if (list.contains(target)) {
                    hit++;
                }
            }
            long cost = System.nanoTime() - start;
            blackhole += hit;
            return cost;
        });
        System.out.println();
    }

    private interface Task {
        long run(Supplier<List<Integer>> factory, int n);
    }

    private static void bench(String label, int n, Task task) {
        StringBuilder line = new StringBuilder(padRight(label, LABEL_W));
        for (Impl impl : Impl.values()) {
            long best = Long.MAX_VALUE;
            for (int round = 0; round < 3; round++) {
                best = Math.min(best, task.run(impl.factory, n));
            }
            line.append(padLeft(format(best), COL_W));
        }
        System.out.println(line);
    }

    // =============================================================== B 部分
    private static void partB() {
        System.out.println("=== B. CopyOnWriteArrayList：读极快，写极慢 ===");
        System.out.println("它每次写都把整个底层数组 Arrays.copyOf 一份，所以单次 add 是 O(n)，");
        System.out.println("n 次 add 累计 O(n²)。读则是直接访问数组、完全无锁。\n");

        int writeN = 20_000;
        long cowWrite = Long.MAX_VALUE;
        long arrWrite = Long.MAX_VALUE;
        for (int round = 0; round < 3; round++) {
            List<Integer> cow = new CopyOnWriteArrayList<>();
            long t = System.nanoTime();
            for (int i = 0; i < writeN; i++) {
                cow.add(i);
            }
            cowWrite = Math.min(cowWrite, System.nanoTime() - t);
            blackhole += cow.size();

            List<Integer> arr = new ArrayList<>();
            t = System.nanoTime();
            for (int i = 0; i < writeN; i++) {
                arr.add(i);
            }
            arrWrite = Math.min(arrWrite, System.nanoTime() - t);
            blackhole += arr.size();
        }
        System.out.printf("%d 次尾部 add：%n", writeN);
        System.out.printf("  ArrayList            : %10s%n", format(arrWrite));
        System.out.printf("  CopyOnWriteArrayList : %10s   <- 慢约 %d 倍%n",
                format(cowWrite), Math.max(1, cowWrite / Math.max(1, arrWrite)));

        // 读测试：先用 addAll 一次性装入，避开逐个 add 的二次开销
        int readN = 100_000;
        List<Integer> seed = filled(ArrayList::new, readN);
        List<Integer> cow = new CopyOnWriteArrayList<>(seed);
        List<Integer> arr = new ArrayList<>(seed);

        long cowRead = Long.MAX_VALUE;
        long arrRead = Long.MAX_VALUE;
        for (int round = 0; round < 3; round++) {
            long t = System.nanoTime();
            long sum = 0;
            for (int i = 0; i < readN; i++) {
                sum += arr.get(i);
            }
            arrRead = Math.min(arrRead, System.nanoTime() - t);
            blackhole += sum;

            t = System.nanoTime();
            sum = 0;
            for (int i = 0; i < readN; i++) {
                sum += cow.get(i);
            }
            cowRead = Math.min(cowRead, System.nanoTime() - t);
            blackhole += sum;
        }
        System.out.printf("%n%d 次 get(i)：%n", readN);
        System.out.printf("  ArrayList            : %10s%n", format(arrRead));
        System.out.printf("  CopyOnWriteArrayList : %10s   <- 读基本没有差距%n", format(cowRead));

        System.out.println("\n适用判断：写次数远小于读次数（比如启动时装配一次、之后只读的监听器列表、");
        System.out.println("配置白名单）才用 COW。有持续写入就别用。");
        System.out.println("提示：构造时传入已有集合（new CopyOnWriteArrayList<>(seed)）或用 addAll，");
        System.out.println("只拷贝一次数组，比循环逐个 add 快几个数量级。");
        System.out.println();
    }

    // =============================================================== C 部分
    private static void partC() {
        System.out.println("=== C. 频繁 contains 说明你要的是 Set，不是 List ===");
        int n = 100_000;
        List<Integer> list = filled(ArrayList::new, n);
        Set<Integer> set = new HashSet<>(list);
        Integer target = n - 1;

        long listCost = Long.MAX_VALUE;
        long setCost = Long.MAX_VALUE;
        for (int round = 0; round < 3; round++) {
            long t = System.nanoTime();
            int hit = 0;
            for (int i = 0; i < 20_000; i++) {
                if (list.contains(target)) {
                    hit++;
                }
            }
            listCost = Math.min(listCost, System.nanoTime() - t);
            blackhole += hit;

            t = System.nanoTime();
            hit = 0;
            for (int i = 0; i < 20_000; i++) {
                if (set.contains(target)) {
                    hit++;
                }
            }
            setCost = Math.min(setCost, System.nanoTime() - t);
            blackhole += hit;
        }
        System.out.printf("在 %d 个元素里查最后一个，重复 20000 次：%n", n);
        System.out.printf("  ArrayList.contains : %10s   （O(n)，每次要比最多 %d 次 equals）%n",
                format(listCost), n);
        System.out.printf("  HashSet.contains   : %10s   （O(1)，算一次 hash）%n", format(setCost));
        System.out.printf("  相差约 %d 倍%n", Math.max(1, listCost / Math.max(1, setCost)));
        System.out.println("这个差距换数据结构才能解决，优化循环写法没用。");
        System.out.println("如果既要顺序又要快速查找：用 LinkedHashSet，或 List + HashSet 双结构。");
        System.out.println();
    }

    // =============================================================== D 部分
    private static void partD() {
        System.out.println("=== D. synchronizedList 包装的开销 ===");
        int n = 2_000_000;
        long plainBest = Long.MAX_VALUE;
        long syncBest = Long.MAX_VALUE;
        for (int round = 0; round < 3; round++) {
            List<Integer> plain = new ArrayList<>(n);
            long t = System.nanoTime();
            for (int i = 0; i < n; i++) {
                plain.add(i);
            }
            plainBest = Math.min(plainBest, System.nanoTime() - t);
            blackhole += plain.size();

            List<Integer> sync = Collections.synchronizedList(new ArrayList<>(n));
            t = System.nanoTime();
            for (int i = 0; i < n; i++) {
                sync.add(i);
            }
            syncBest = Math.min(syncBest, System.nanoTime() - t);
            blackhole += sync.size();
        }
        System.out.printf("%d 次 add：%n", n);
        System.out.printf("  ArrayList            : %10s%n", format(plainBest));
        System.out.printf("  synchronizedList     : %10s%n", format(syncBest));
        System.out.println("单线程无竞争时，JIT 的锁优化让差距不大；但真有多线程竞争时，");
        System.out.println("所有线程排队过同一把锁，吞吐会显著下降。");
        System.out.println();
    }

    // =============================================================== 结论
    private static void complexityTable() {
        System.out.println("=== 时间复杂度对照（理论值）===");
        System.out.println("| 操作               | ArrayList | LinkedList | 为什么                        |");
        System.out.println("|--------------------|-----------|------------|-------------------------------|");
        System.out.println("| get(i) / set(i)    | O(1)      | O(n)       | 数组按偏移算地址，链表要走指针|");
        System.out.println("| add(e) 尾部        | O(1) 均摊 | O(1)       | ArrayList 偶尔触发扩容拷贝    |");
        System.out.println("| add(0, e) 头部     | O(n)      | O(1)       | 数组要把全部元素右移一格      |");
        System.out.println("| add(i, e) 中间     | O(n)      | O(n)       | 链表的 O(n) 花在「走到 i」上  |");
        System.out.println("| remove(i)          | O(n)      | O(n)       | 同上                          |");
        System.out.println("| contains / indexOf | O(n)      | O(n)       | 都要逐个 equals               |");
        System.out.println("| 遍历               | O(n)      | O(n)       | 数组常数小得多（CPU 缓存命中）|");
        System.out.println();
    }

    private static void conclusion() {
        System.out.println("=== 四条实用结论 ===");
        System.out.println("1. 默认用 ArrayList。最常见的两个操作（尾部添加、下标读取）它都最快。");
        System.out.println("2. LinkedList 的理论优势在实测里几乎兑现不了。需要两端操作就用 ArrayDeque。");
        System.out.println("3. 频繁 contains 就换 Set，这是数据结构问题，不是代码优化问题。");
        System.out.println("4. 知道大概元素数量时，构造时传容量：new ArrayList<>(1000)。");
        System.out.println();
        System.out.println("（blackhole = " + (blackhole == 0 ? 0 : 1) + "，仅用于防止 JIT 消除计算）");
    }
}
