import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Vector;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * ArrayList 不是线程安全的 —— 复现问题，再看三种解法各自的边界。
 * <p>
 * 多线程程序的输出带随机性：每次运行丢多少个元素、抛什么异常都可能不同。
 * 稳定的是「会出错」这个结论本身。
 */
public class ConcurrentListDemo {

    private static final int THREADS = 10;
    private static final int PER_THREAD = 10_000;
    private static final int EXPECTED = THREADS * PER_THREAD;

    public static void main(String[] args) throws Exception {
        reproduceDataLoss();
        whyItBreaks();
        solution1Synchronized();
        solution2SynchronizedList();
        solution3CopyOnWrite();
        synchronizedListIterationStillNeedsLock();
        howToChoose();
    }

    // ----------------------------------------------------------- 1. 复现
    private static void reproduceDataLoss() throws Exception {
        System.out.println("=== 1. 复现：10 个线程各往 ArrayList 里 add 1 万个元素 ===");
        System.out.println("期望 size = " + EXPECTED + "\n");

        for (int round = 1; round <= 5; round++) {
            List<Integer> list = new ArrayList<>();
            String error = runConcurrently(list);
            long nulls = countNulls(list);
            System.out.printf("第 %d 轮：size = %6d（少了 %5d 个），null 空洞 %d 个%s%n",
                    round, list.size(), EXPECTED - list.size(), nulls,
                    error == null ? "" : "，异常：" + error);
        }
        System.out.println("\n三种可观察到的故障：");
        System.out.println("  a) size 小于预期  —— 两个线程同时写同一个下标，后者覆盖前者");
        System.out.println("  b) 出现 null 空洞 —— size 已经自增，但元素还没写进去");
        System.out.println("  c) ArrayIndexOutOfBoundsException —— 扩容过程中另一个线程按旧容量写入");
    }

    /** @return 捕获到的异常名，没有则返回 null */
    private static String runConcurrently(List<Integer> list) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        CountDownLatch done = new CountDownLatch(THREADS);
        StringBuilder error = new StringBuilder();

        for (int t = 0; t < THREADS; t++) {
            final int base = t * PER_THREAD;
            pool.submit(() -> {
                try {
                    start.await();
                    for (int i = 0; i < PER_THREAD; i++) {
                        list.add(base + i);
                    }
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                } catch (RuntimeException e) {
                    synchronized (error) {
                        if (error.isEmpty()) {
                            error.append(e.getClass().getSimpleName());
                        }
                    }
                } finally {
                    done.countDown();
                }
            });
        }
        start.countDown();
        done.await(30, TimeUnit.SECONDS);
        pool.shutdown();
        pool.awaitTermination(10, TimeUnit.SECONDS);
        return error.isEmpty() ? null : error.toString();
    }

    private static long countNulls(List<Integer> list) {
        long count = 0;
        for (int i = 0; i < list.size(); i++) {
            try {
                if (list.get(i) == null) {
                    count++;
                }
            } catch (RuntimeException e) {
                break;
            }
        }
        return count;
    }

    // ----------------------------------------------------------- 2. 原理
    private static void whyItBreaks() {
        System.out.println("\n=== 2. 为什么会错：add 不是原子操作 ===");
        System.out.println("ArrayList.add 的核心是两步：");
        System.out.println("    elementData[size] = e;   // 第一步：写入");
        System.out.println("    size = size + 1;         // 第二步：改计数");
        System.out.println();
        System.out.println("线程 A 和 B 同时看到 size = 5：");
        System.out.println("    A: elementData[5] = \"a\"");
        System.out.println("    B: elementData[5] = \"b\"   <- 覆盖了 A 写的值");
        System.out.println("    A: size = 6");
        System.out.println("    B: size = 7               <- 下标 6 从没被写过，留下 null");
        System.out.println("结果：丢了一个元素，还多了一个 null。");
        System.out.println();
        System.out.println("扩容时更糟：A 正在把老数组拷到新数组，B 按老的 elementData 引用写入，");
        System.out.println("写进了即将被丢弃的数组，或者按新 size 写超出老数组长度 -> 数组越界。");
    }

    // ------------------------------------------------------ 3. 解法一：加锁
    private static void solution1Synchronized() throws Exception {
        System.out.println("\n=== 3. 解法一：自己 synchronized ===");
        List<Integer> list = new ArrayList<>();
        Object lock = new Object();

        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch done = new CountDownLatch(THREADS);
        long start = System.nanoTime();
        for (int t = 0; t < THREADS; t++) {
            final int base = t * PER_THREAD;
            pool.submit(() -> {
                try {
                    for (int i = 0; i < PER_THREAD; i++) {
                        synchronized (lock) {
                            list.add(base + i);
                        }
                    }
                } finally {
                    done.countDown();
                }
            });
        }
        done.await(30, TimeUnit.SECONDS);
        pool.shutdown();
        long cost = (System.nanoTime() - start) / 1_000_000;
        System.out.printf("size = %d（期望 %d）%s，耗时 %d ms%n",
                list.size(), EXPECTED, list.size() == EXPECTED ? " 正确" : " 错误", cost);
        System.out.println("优点：锁的范围完全由你控制，组合操作也能保证原子");
        System.out.println("缺点：容易漏加（某个地方忘了就白锁）、容易锁错对象");
    }

    // -------------------------------------- 4. 解法二：synchronizedList
    private static void solution2SynchronizedList() throws Exception {
        System.out.println("\n=== 4. 解法二：Collections.synchronizedList ===");
        List<Integer> list = Collections.synchronizedList(new ArrayList<>());
        long start = System.nanoTime();
        runConcurrently(list);
        long cost = (System.nanoTime() - start) / 1_000_000;
        System.out.printf("size = %d（期望 %d）%s，耗时 %d ms%n",
                list.size(), EXPECTED, list.size() == EXPECTED ? " 正确" : " 错误", cost);
        System.out.println("它把每个方法都用 synchronized(mutex) 包了一层，和 Vector 等价。");
        System.out.println("类型：" + list.getClass().getSimpleName());

        System.out.println("\n但组合操作仍然不安全 —— 下面这段在并发下会产生重复：");
        System.out.println("    if (!list.contains(x)) { list.add(x); }   // 两次加锁，中间有缝");
        List<Integer> l = Collections.synchronizedList(new ArrayList<>());
        ExecutorService pool = Executors.newFixedThreadPool(20);
        CountDownLatch done = new CountDownLatch(20);
        for (int t = 0; t < 20; t++) {
            pool.submit(() -> {
                try {
                    for (int i = 0; i < 100; i++) {
                        if (!l.contains(i)) {
                            l.add(i);
                        }
                    }
                } finally {
                    done.countDown();
                }
            });
        }
        done.await(30, TimeUnit.SECONDS);
        pool.shutdown();
        System.out.printf("期望 100 个不重复元素，实际 size = %d，去重后 %d%n",
                l.size(), l.stream().distinct().count());
        System.out.println("要修就得自己再包一层锁 —— 这时候方法级的锁就是多余开销了。");
    }

    // ---------------------------------- 5. 解法三：CopyOnWriteArrayList
    private static void solution3CopyOnWrite() throws Exception {
        System.out.println("\n=== 5. 解法三：CopyOnWriteArrayList ===");
        // 规模降到 1/10，否则 O(n²) 的拷贝会跑很久
        int threads = 10;
        int perThread = 1000;
        List<Integer> cow = new CopyOnWriteArrayList<>();
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch done = new CountDownLatch(threads);
        long start = System.nanoTime();
        for (int t = 0; t < threads; t++) {
            final int base = t * perThread;
            pool.submit(() -> {
                try {
                    for (int i = 0; i < perThread; i++) {
                        cow.add(base + i);
                    }
                } finally {
                    done.countDown();
                }
            });
        }
        done.await(60, TimeUnit.SECONDS);
        pool.shutdown();
        long cost = (System.nanoTime() - start) / 1_000_000;
        System.out.printf("%d 个线程各 add %d 个：size = %d（期望 %d）%s，耗时 %d ms%n",
                threads, perThread, cow.size(), threads * perThread,
                cow.size() == threads * perThread ? " 正确" : " 错误", cost);
        System.out.println("注意这里规模只有前面的 1/10，耗时却可能更高 —— 写操作代价是 O(n)。");

        System.out.println("\n它的实现：写的时候加 ReentrantLock，把整个数组复制一份，改完再换引用。");
        System.out.println("    final void setArray(Object[] a) { array = a; }   // array 字段是 volatile");
        System.out.println("读操作完全不加锁，直接读 volatile 数组引用。");
        System.out.println();
        System.out.println("适用场景：读远多于写。比如：");
        System.out.println("  监听器列表（启动注册一次，之后每次事件都遍历）");
        System.out.println("  配置/白名单（偶尔刷新，持续被读）");
        System.out.println("不适用：持续写入的场景，比如用它收集并发任务的结果。");
    }

    // -------------------------- 6. synchronizedList 遍历仍需外部加锁
    private static void synchronizedListIterationStillNeedsLock() throws Exception {
        System.out.println("\n=== 6. 容易漏的一点：synchronizedList 遍历必须自己加锁 ===");
        List<Integer> list = Collections.synchronizedList(new ArrayList<>());
        for (int i = 0; i < 1000; i++) {
            list.add(i);
        }

        // 错误写法：一边遍历一边有别的线程写
        Thread writer = new Thread(() -> {
            for (int i = 0; i < 5000; i++) {
                list.add(i);
            }
        });
        String err = null;
        writer.start();
        try {
            long sum = 0;
            for (int v : list) {          // iterator() 本身没有加锁保护
                sum += v;
            }
            System.out.println("遍历成功（和 " + sum + "），但这次只是运气好");
        } catch (RuntimeException e) {
            err = e.getClass().getSimpleName();
            System.out.println("直接增强 for 遍历 -> " + err);
        }
        writer.join();
        System.out.println("  synchronizedList 的 iterator() 方法注释里明确写了：调用方必须手动同步");

        System.out.println("\n正确写法：");
        List<Integer> l2 = Collections.synchronizedList(new ArrayList<>(List.of(1, 2, 3)));
        synchronized (l2) {                 // 锁对象就是这个包装后的列表本身
            Iterator<Integer> it = l2.iterator();
            long sum = 0;
            while (it.hasNext()) {
                sum += it.next();
            }
            System.out.println("    synchronized (l2) { for (...) }  -> 和 = " + sum);
        }
        System.out.println("  （Vector 也是同样的问题，它的 iterator 也没有锁）");
        System.out.println("  CopyOnWriteArrayList 没有这个问题，它的迭代器是快照，永远不抛 CME。");
    }

    // ----------------------------------------------------------- 7. 选型
    private static void howToChoose() {
        System.out.println("\n=== 7. 怎么选 ===");
        System.out.println("| 场景                                   | 选择                        |");
        System.out.println("|----------------------------------------|-----------------------------|");
        System.out.println("| 单线程（绝大多数情况）                 | ArrayList                   |");
        System.out.println("| 局部变量，不逃逸出方法                 | ArrayList（天然安全）       |");
        System.out.println("| 读多写极少（监听器、配置）             | CopyOnWriteArrayList        |");
        System.out.println("| 读写都多                               | 加锁的 ArrayList 或换数据结构|");
        System.out.println("| 并发收集任务结果                       | 用 Future 收集，别共享 List |");
        System.out.println("| 生产者消费者                           | BlockingQueue，不是 List    |");
        System.out.println();
        System.out.println("最优先的思路是【不共享】：");
        System.out.println("  每个线程算自己的局部 List，最后在主线程合并。");
        System.out.println("  这样完全不需要任何同步。");

        System.out.println("\n示例：用 Stream 的并行收集替代共享 List");
        List<Integer> result = java.util.stream.IntStream.range(0, 100_000)
                .parallel()
                .boxed()
                .filter(i -> i % 1000 == 0)
                .toList();
        System.out.println("  parallel().filter().toList() -> size = " + result.size()
                + "，前 5 个 " + result.subList(0, 5));
        System.out.println("  结果正确且有序，内部用的是分治 + 合并，没有共享可变状态。");

        System.out.println("\n反例（别这么写）：");
        System.out.println("    List<Integer> result = new ArrayList<>();");
        System.out.println("    stream.parallel().forEach(result::add);   // 并发写 ArrayList，必错");
        List<Integer> bad = new ArrayList<>();
        try {
            java.util.stream.IntStream.range(0, 100_000).parallel().boxed().forEach(bad::add);
            System.out.println("  实测 size = " + bad.size() + "（期望 100000）"
                    + (bad.size() == 100_000 ? "，这次碰巧对了，但不可依赖" : "，丢数据了"));
        } catch (RuntimeException e) {
            System.out.println("  实测直接抛 " + e.getClass().getSimpleName()
                    + "，size = " + bad.size());
        }
        System.out.println("  要在 forEach 里收集，得用 forEachOrdered + 同步容器，");
        System.out.println("  但那样就失去并行的意义了 —— 正确做法是用 collect/toList。");
    }
}
