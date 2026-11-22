import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;
import java.util.Stack;
import java.util.Vector;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Vector 与 Stack：为什么现在不用了。
 * <p>
 * 三个理由：
 * 1. 每个方法都加锁，单线程下白付代价
 * 2. 方法级加锁挡不住组合操作的竞态，"线程安全"是假的安全感
 * 3. Stack 的遍历顺序和弹栈顺序相反，是实打实的坑
 */
public class VectorStackDemo {

    public static void main(String[] args) throws Exception {
        vectorBasics();
        syncCostsMoney();
        methodLockIsNotEnough();
        stackIterationTrap();
        whatToUseInstead();
    }

    // ------------------------------------------------------- 1. Vector 基础
    private static void vectorBasics() {
        System.out.println("=== 1. Vector 用起来和 ArrayList 一样 ===");
        Vector<String> v = new Vector<>();
        v.add("A");
        v.add("B");
        v.addElement("C");          // Vector 独有的老式方法名
        System.out.println("Vector     : " + v);
        System.out.println("elementAt(0) = " + v.elementAt(0) + "（等价于 get(0)，老 API）");

        System.out.println("\n和 ArrayList 的两处实现差别：");
        System.out.println("  扩容倍数：ArrayList 1.5 倍，Vector 2 倍（capacityIncrement 为 0 时）");
        System.out.println("  线程安全：Vector 的 add/get/size 等方法都带 synchronized");
        System.out.println("  默认容量：两者都是 10，但 Vector 构造时就分配，ArrayList 懒加载");
    }

    // ------------------------------------------------------- 2. 加锁的代价
    private static void syncCostsMoney() {
        System.out.println("\n=== 2. 单线程下加锁是纯损耗（各 2000 万次 add，取 3 轮最好成绩）===");
        int n = 20_000_000;
        long arrayBest = Long.MAX_VALUE;
        long vectorBest = Long.MAX_VALUE;

        for (int round = 0; round < 3; round++) {
            long t1 = System.nanoTime();
            List<Integer> a = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                a.add(i);
            }
            arrayBest = Math.min(arrayBest, System.nanoTime() - t1);

            long t2 = System.nanoTime();
            List<Integer> v = new Vector<>(n);
            for (int i = 0; i < n; i++) {
                v.add(i);
            }
            vectorBest = Math.min(vectorBest, System.nanoTime() - t2);
        }
        System.out.printf("ArrayList : %4d ms%n", arrayBest / 1_000_000);
        System.out.printf("Vector    : %4d ms%n", vectorBest / 1_000_000);
        System.out.println("差距不算夸张（JIT 的偏向锁/锁消除帮了忙），但这是白花的钱 ——");
        System.out.println("绝大多数 List 根本不会被多线程访问。");
    }

    // ------------------------------------------- 3. 方法级加锁不等于线程安全
    private static void methodLockIsNotEnough() throws Exception {
        System.out.println("\n=== 3. 关键问题：方法加锁挡不住组合操作 ===");
        System.out.println("下面这段「检查再添加」的代码，在 Vector 上依然会出错：");
        System.out.println("  if (!v.contains(x)) { v.add(x); }   // 两个方法各自加锁，中间有缝");

        for (int attempt = 1; attempt <= 3; attempt++) {
            Vector<Integer> v = new Vector<>();
            int threads = 20;
            ExecutorService pool = Executors.newFixedThreadPool(threads);
            CountDownLatch start = new CountDownLatch(1);
            CountDownLatch done = new CountDownLatch(threads);

            for (int t = 0; t < threads; t++) {
                pool.submit(() -> {
                    try {
                        start.await();
                        for (int i = 0; i < 200; i++) {
                            if (!v.contains(i)) {   // 锁在这里释放了
                                v.add(i);           // 别的线程可能已经加过了
                            }
                        }
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    } finally {
                        done.countDown();
                    }
                });
            }
            start.countDown();
            done.await();
            pool.shutdown();

            long distinct = v.stream().distinct().count();
            System.out.printf("第 %d 次：期望 200 个不重复元素，实际 size = %d，去重后 = %d%s%n",
                    attempt, v.size(), distinct,
                    v.size() == 200 ? "" : "  <- 出现重复，组合操作不是原子的");
        }
        System.out.println("要修正，还是得自己 synchronized 包住整段 —— 那 Vector 的方法锁就纯属多余了。");
    }

    // --------------------------------------------------- 4. Stack 的遍历陷阱
    private static void stackIterationTrap() {
        System.out.println("\n=== 4. Stack 最大的坑：遍历顺序 ≠ 弹栈顺序 ===");
        Stack<String> stack = new Stack<>();
        stack.push("第1个进");
        stack.push("第2个进");
        stack.push("第3个进");

        System.out.println("直接打印      : " + stack + "   <- 看起来是「先进的在前」");
        System.out.print("增强 for 遍历 : ");
        for (String s : stack) {
            System.out.print(s + " ");
        }
        System.out.println("  <- 从栈底到栈顶");

        System.out.print("实际弹栈顺序  : ");
        Stack<String> copy = new Stack<>();
        copy.addAll(stack);
        while (!copy.isEmpty()) {
            System.out.print(copy.pop() + " ");
        }
        System.out.println("  <- 从栈顶到栈底，和遍历正好相反");

        System.out.println("\n原因：Stack 继承自 Vector，push 实际是往数组尾部 add，");
        System.out.println("而遍历是从数组下标 0 开始 —— 两个方向。");
        System.out.println("写出「遍历栈来处理元素」的代码，顺序就是错的，而且不报错。");

        System.out.println("\n对比 ArrayDeque 当栈用，遍历顺序和弹栈顺序一致：");
        Deque<String> deque = new ArrayDeque<>();
        deque.push("第1个进");
        deque.push("第2个进");
        deque.push("第3个进");
        System.out.println("直接打印      : " + deque);
        System.out.print("增强 for 遍历 : ");
        for (String s : deque) {
            System.out.print(s + " ");
        }
        System.out.println("  <- 栈顶在前，符合直觉");

        System.out.println("\n另外 Stack 还有两个历史遗留方法：");
        System.out.println("  search(\"第1个进\") = " + stack.search("第1个进")
                + "（返回从栈顶算起的距离，从 1 开始，不是 0）");
        System.out.println("  peek()            = " + stack.peek());
    }

    // ------------------------------------------------------------ 5. 替代方案
    private static void whatToUseInstead() {
        System.out.println("\n=== 5. 该用什么 ===");
        System.out.println("| 旧写法                | 换成                                    |");
        System.out.println("| new Vector<>()        | new ArrayList<>()                       |");
        System.out.println("| 需要同步的 List       | Collections.synchronizedList / CopyOnWriteArrayList |");
        System.out.println("| new Stack<>()         | new ArrayDeque<>()                      |");
        System.out.println("| 需要同步的栈/队列     | ConcurrentLinkedDeque / LinkedBlockingDeque |");

        System.out.println("\n示例：");
        List<String> sync = Collections.synchronizedList(new ArrayList<>());
        sync.add("A");
        System.out.println("  Collections.synchronizedList(new ArrayList<>()) -> " + sync);
        System.out.println("  它和 Vector 一样是方法级加锁，同样挡不住组合操作，但至少是显式声明的。");

        System.out.println("\nVector 和 Stack 没有被标记 @Deprecated，老代码还能跑，");
        System.out.println("但 JDK 文档里明确建议用新类替代。新代码里不要再出现它们。");
    }
}
