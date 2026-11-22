import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.List;

/**
 * ArrayList 的扩容机制。
 * <p>
 * 三件事：
 * 1. 真实容量变化（反射读 elementData.length，需要 --add-opens）
 * 2. 不依赖反射的等价推演（自己实现一遍同样的算法）
 * 3. 预设容量对性能的影响
 * <p>
 * 运行（想看真实容量）：
 * javac -encoding UTF-8 ArrayListGrowthDemo.java
 * java --add-opens java.base/java.util=ALL-UNNAMED ArrayListGrowthDemo
 * <p>
 * 不加 --add-opens 也能跑，只是第 1 部分会提示跳过。
 */
public class ArrayListGrowthDemo {

    public static void main(String[] args) {
        realCapacity();
        simulateGrowth();
        initialCapacityMatters();
        trimAndEnsure();
    }

    // ----------------------------------------------------------- 1. 真实容量
    private static void realCapacity() {
        System.out.println("=== 1. 真实容量变化（反射观察 elementData） ===");
        List<Integer> list = new ArrayList<>();
        Integer prev = capacityOf(list);
        if (prev == null) {
            System.out.println("当前 JVM 不允许反射访问 java.util，跳过。");
            System.out.println("加上这个参数再跑：java --add-opens java.base/java.util=ALL-UNNAMED ArrayListGrowthDemo");
            return;
        }
        System.out.println("new ArrayList<>() 初始容量 = " + prev + "（懒加载，还没分配数组）");

        for (int i = 1; i <= 40; i++) {
            list.add(i);
            Integer now = capacityOf(list);
            if (now != null && !now.equals(prev)) {
                System.out.printf("添加第 %2d 个元素时扩容：%2d -> %2d%n", i, prev, now);
                prev = now;
            }
        }
        System.out.println("最终 size = " + list.size() + "，capacity = " + prev);
    }

    private static Integer capacityOf(List<?> list) {
        try {
            Field f = ArrayList.class.getDeclaredField("elementData");
            f.setAccessible(true);
            return ((Object[]) f.get(list)).length;
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    // ----------------------------------------------------------- 2. 算法推演
    private static void simulateGrowth() {
        System.out.println("\n=== 2. 扩容算法：newCapacity = oldCapacity + (oldCapacity >> 1) ===");
        System.out.println("也就是每次扩到原来的 1.5 倍（向下取整）");
        int cap = 10;    // 第一次 add 时从 0 直接分配成 10
        System.out.print("容量序列：0 -> 10");
        for (int i = 0; i < 8; i++) {
            cap = cap + (cap >> 1);
            System.out.print(" -> " + cap);
        }
        System.out.println(" -> ...");

        System.out.println("\n验证 >> 1 就是除以 2：");
        for (int c : new int[]{10, 15, 22, 33, 49}) {
            System.out.printf("  %2d + (%2d >> 1) = %2d + %2d = %d%n", c, c, c, c >> 1, c + (c >> 1));
        }

        System.out.println("\n扩容的真实代价：Arrays.copyOf 把老数组整体拷到新数组");
        System.out.println("所以扩容是 O(n)，但因为 1.5 倍是指数增长，n 次 add 的均摊成本仍是 O(1)");
    }

    // ----------------------------------------------------------- 3. 预设容量
    private static void initialCapacityMatters() {
        System.out.println("\n=== 3. 预设容量的收益（各 300 万元素，取 3 轮最好成绩）===");
        int n = 3_000_000;

        long noCap = Long.MAX_VALUE;
        long withCap = Long.MAX_VALUE;
        for (int round = 0; round < 3; round++) {
            long t1 = System.nanoTime();
            List<Integer> a = new ArrayList<>();
            for (int i = 0; i < n; i++) {
                a.add(i);
            }
            noCap = Math.min(noCap, System.nanoTime() - t1);

            long t2 = System.nanoTime();
            List<Integer> b = new ArrayList<>(n);
            for (int i = 0; i < n; i++) {
                b.add(i);
            }
            withCap = Math.min(withCap, System.nanoTime() - t2);
        }
        System.out.printf("new ArrayList<>()      : %4d ms（扩容约 %d 次）%n",
                noCap / 1_000_000, growCount(n));
        System.out.printf("new ArrayList<>(%d): %4d ms（0 次扩容）%n", n, withCap / 1_000_000);
        System.out.println("结论：知道大概多少个元素时，构造时就传进去");
    }

    private static int growCount(int n) {
        int cap = 10, count = 0;
        while (cap < n) {
            cap = cap + (cap >> 1);
            count++;
        }
        return count;
    }

    // ----------------------------------------------------------- 4. 两个工具
    private static void trimAndEnsure() {
        System.out.println("\n=== 4. ensureCapacity 与 trimToSize ===");
        ArrayList<Integer> list = new ArrayList<>();
        list.ensureCapacity(1000);          // 提前扩到 1000，避免中途反复扩容
        for (int i = 0; i < 10; i++) {
            list.add(i);
        }
        Integer before = capacityOf(list);
        list.trimToSize();                  // 把容量削到 size，释放多余内存
        Integer after = capacityOf(list);
        if (before == null) {
            System.out.println("（需要 --add-opens 才能看到容量，此处跳过数值）");
            System.out.println("ensureCapacity(n)：一次性扩到 n，批量添加前调用");
            System.out.println("trimToSize()     ：容量削到 size，长期持有的大列表可以回收内存");
        } else {
            System.out.println("ensureCapacity(1000) 后放 10 个元素，capacity = " + before + "，size = " + list.size());
            System.out.println("trimToSize() 后      capacity = " + after + "，size = " + list.size());
        }
        System.out.println("\n注意：这两个方法只在 ArrayList 上有，List 接口没有。");
        System.out.println("所以要用它们，变量就得声明成 ArrayList 而不是 List。");
    }
}
