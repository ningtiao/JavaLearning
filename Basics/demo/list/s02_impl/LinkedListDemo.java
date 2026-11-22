import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedList;
import java.util.List;
import java.util.ListIterator;
import java.util.Queue;

/**
 * LinkedList：双向链表。
 * <p>
 * 重点打破一个流传很广的说法："LinkedList 中间插入比 ArrayList 快"。
 * 这句话只有在"已经定位到位置"的前提下才成立。
 */
public class LinkedListDemo {

    public static void main(String[] args) {
        structure();
        randomAccessIsSlow();
        theMiddleInsertMyth();
        asQueueAndDeque();
        whyArrayDequeIsBetter();
    }

    // -------------------------------------------------------------- 1. 结构
    private static void structure() {
        System.out.println("=== 1. LinkedList 的结构 ===");
        System.out.println("每个元素是一个 Node：[prev | item | next]");
        System.out.println("LinkedList 本身只持有 first 和 last 两个指针，没有数组，所以永不扩容。");
        System.out.println();
        System.out.println("  null <- [A] <-> [B] <-> [C] -> null");
        System.out.println("          ^first          ^last");
        System.out.println();
        System.out.println("代价：一个 int 存进 ArrayList 约占 4~8 字节（引用），存进 LinkedList");
        System.out.println("要额外带 prev/next 两个引用 + 对象头，单元素内存开销是 ArrayList 的好几倍。");

        LinkedList<String> list = new LinkedList<>(List.of("A", "B", "C"));
        System.out.println("\n列表：" + list);
        System.out.println("头部专用方法 getFirst() = " + list.getFirst()
                + "，addFirst/removeFirst 都是 O(1)");
        System.out.println("尾部专用方法 getLast()  = " + list.getLast()
                + "，addLast/removeLast 都是 O(1)");
    }

    // -------------------------------------------------------- 2. 随机访问慢
    private static void randomAccessIsSlow() {
        System.out.println("\n=== 2. get(i) 是 O(n)：必须从头（或尾）一个个走 ===");
        int n = 100_000;
        List<Integer> linked = new LinkedList<>();
        List<Integer> array = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) {
            linked.add(i);
            array.add(i);
        }

        long t1 = System.nanoTime();
        long sum1 = 0;
        for (int i = 0; i < n; i++) {
            sum1 += array.get(i);
        }
        long arrayCost = System.nanoTime() - t1;

        long t2 = System.nanoTime();
        long sum2 = 0;
        for (int i = 0; i < n; i++) {
            sum2 += linked.get(i);          // 每次都要走链表，整体退化成 O(n²)
        }
        long linkedCost = System.nanoTime() - t2;

        System.out.printf("下标 for 循环遍历 %d 个元素（和校验 %d / %d）：%n", n, sum1, sum2);
        System.out.printf("  ArrayList  : %5d ms%n", arrayCost / 1_000_000);
        System.out.printf("  LinkedList : %5d ms  （慢 %.0f 倍）%n",
                linkedCost / 1_000_000, (double) linkedCost / arrayCost);
        System.out.println("所以遍历 LinkedList 必须用增强 for / Iterator，绝不能用下标 for。");

        long t3 = System.nanoTime();
        long sum3 = 0;
        for (int v : linked) {
            sum3 += v;                      // Iterator 顺着 next 走，整体 O(n)
        }
        System.out.printf("  LinkedList 用增强 for : %5d ms（和校验 %d）%n",
                (System.nanoTime() - t3) / 1_000_000, sum3);

        System.out.println("\n小优化：LinkedList.get(i) 会判断 i 在前半段还是后半段，");
        System.out.println("从近的那一端出发，所以最坏是走 n/2 步，不是 n 步 —— 但仍然是 O(n)。");
    }

    // ------------------------------------------------- 3. "中间插入快"的真相
    private static void theMiddleInsertMyth() {
        System.out.println("\n=== 3. \"LinkedList 中间插入快\" —— 条件成立才快 ===");
        int n = 50_000;

        // 场景 A：用 add(index, e) 在正中间插入
        List<Integer> array = new java.util.ArrayList<>();
        List<Integer> linked = new LinkedList<>();
        for (int i = 0; i < n; i++) {
            array.add(i);
            linked.add(i);
        }

        long t1 = System.nanoTime();
        for (int i = 0; i < 20_000; i++) {
            array.add(array.size() / 2, i);     // 定位 O(1)，搬移 O(n)
        }
        long arrayCost = System.nanoTime() - t1;

        long t2 = System.nanoTime();
        for (int i = 0; i < 20_000; i++) {
            linked.add(linked.size() / 2, i);   // 定位 O(n)，接指针 O(1)
        }
        long linkedCost = System.nanoTime() - t2;

        System.out.println("场景 A：用 add(size()/2, e) 在中间插 2 万次");
        System.out.printf("  ArrayList  : %5d ms（System.arraycopy 是 native 的块内存移动，极快）%n",
                arrayCost / 1_000_000);
        System.out.printf("  LinkedList : %5d ms（光是走到中间就要 n/2 次指针跳转）%n",
                linkedCost / 1_000_000);
        System.out.println("  -> 这个场景 ArrayList 通常更快，和所谓的「常识」相反");

        // 场景 B：已经持有 ListIterator，不需要定位
        List<Integer> linked2 = new LinkedList<>();
        List<Integer> array2 = new java.util.ArrayList<>();
        for (int i = 0; i < n; i++) {
            linked2.add(i);
            array2.add(i);
        }

        long t3 = System.nanoTime();
        ListIterator<Integer> lit = linked2.listIterator(n / 2);
        for (int i = 0; i < 20_000; i++) {
            lit.add(i);                        // 真正的 O(1) 插入
        }
        long linkedIterCost = System.nanoTime() - t3;

        long t4 = System.nanoTime();
        ListIterator<Integer> ait = array2.listIterator(n / 2);
        for (int i = 0; i < 20_000; i++) {
            ait.add(i);                        // 仍然要搬移后半段
        }
        long arrayIterCost = System.nanoTime() - t4;

        System.out.println("\n场景 B：先 listIterator(n/2) 定位好，再连续 add 2 万次");
        System.out.printf("  ArrayList  : %5d ms%n", arrayIterCost / 1_000_000);
        System.out.printf("  LinkedList : %5d ms%n", linkedIterCost / 1_000_000);
        System.out.println("  -> 这才是 LinkedList 真正的优势场景");

        System.out.println("\n结论：LinkedList 的 O(1) 插入，前提是「你已经站在那个位置上」。");
        System.out.println("只要还需要按下标定位，定位本身的 O(n) 就把优势吃掉了。");
    }

    // ---------------------------------------------------- 4. 当队列/栈用
    private static void asQueueAndDeque() {
        System.out.println("\n=== 4. LinkedList 同时是 Queue 和 Deque ===");
        System.out.println("类声明：class LinkedList<E> implements List<E>, Deque<E>");

        Queue<String> queue = new LinkedList<>();
        queue.offer("任务1");
        queue.offer("任务2");
        queue.offer("任务3");
        System.out.println("\n当队列（FIFO）：" + queue);
        System.out.println("  peek() 看队首不删 : " + queue.peek() + "，队列仍是 " + queue);
        System.out.println("  poll() 取队首并删 : " + queue.poll() + "，队列变成 " + queue);

        Deque<String> stack = new LinkedList<>();
        stack.push("第1层");
        stack.push("第2层");
        stack.push("第3层");
        System.out.println("\n当栈（LIFO）：" + stack + "（push 插到头部）");
        System.out.println("  pop() 弹栈顶 : " + stack.pop() + "，栈变成 " + stack);

        System.out.println("\n两套 API 的对照（空列表时的行为差别最大）：");
        LinkedList<String> empty = new LinkedList<>();
        System.out.println("  peek()        -> " + empty.peek() + "（Queue 风格：返回 null）");
        System.out.println("  poll()        -> " + empty.poll() + "（Queue 风格：返回 null）");
        try {
            empty.getFirst();
        } catch (Exception e) {
            System.out.println("  getFirst()    -> " + e.getClass().getSimpleName() + "（List 风格：抛异常）");
        }
        try {
            empty.element();
        } catch (Exception e) {
            System.out.println("  element()     -> " + e.getClass().getSimpleName() + "（Queue 风格的抛异常版）");
        }
    }

    // ------------------------------------------------- 5. 队列场景选 ArrayDeque
    private static void whyArrayDequeIsBetter() {
        System.out.println("\n=== 5. 需要队列/栈时，优先 ArrayDeque ===");
        int n = 2_000_000;

        long t1 = System.nanoTime();
        Deque<Integer> ad = new ArrayDeque<>();
        for (int i = 0; i < n; i++) {
            ad.addLast(i);
        }
        while (!ad.isEmpty()) {
            ad.pollFirst();
        }
        long adCost = System.nanoTime() - t1;

        long t2 = System.nanoTime();
        Deque<Integer> ll = new LinkedList<>();
        for (int i = 0; i < n; i++) {
            ll.addLast(i);
        }
        while (!ll.isEmpty()) {
            ll.pollFirst();
        }
        long llCost = System.nanoTime() - t2;

        System.out.printf("%d 次入队 + %d 次出队：%n", n, n);
        System.out.printf("  ArrayDeque : %4d ms（循环数组，无节点对象，缓存友好）%n", adCost / 1_000_000);
        System.out.printf("  LinkedList : %4d ms（每个元素都要 new 一个 Node）%n", llCost / 1_000_000);
        System.out.println("\nJDK 文档对 Stack 和 LinkedList 当栈用都不推荐，官方建议 ArrayDeque。");
        System.out.println("LinkedList 现在几乎没有非它不可的场景 —— 它的存在价值主要是教学意义。");
    }
}
