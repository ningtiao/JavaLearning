import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.Collectors;

/**
 * 遍历中删除元素：List 最高频的线上事故。
 * <p>
 * 包含两个现象：
 * 1. 抛 ConcurrentModificationException（还算幸运，立刻暴露）
 * 2. 不抛异常但漏删（更危险，静默出错）
 * <p>
 * 以及五种正确写法。
 */
public class IterationRemoveDemo {

    public static void main(String[] args) {
        crashCase();
        silentBugCase();
        whyItHappens();
        correctWays();
        cowDoesNotThrow();
        alsoAppliesToAdd();
    }

    private static List<String> sample() {
        return new ArrayList<>(List.of("A", "B", "删", "C", "D"));
    }

    // -------------------------------------------------------- 1. 抛异常的情况
    private static void crashCase() {
        System.out.println("=== 1. 增强 for 里删除 -> ConcurrentModificationException ===");
        List<String> list = sample();
        System.out.println("原始列表：" + list + "，要删掉 \"删\"");
        try {
            for (String s : list) {
                if ("删".equals(s)) {
                    list.remove(s);          // 炸
                }
            }
            System.out.println("居然没炸？" + list);
        } catch (Exception e) {
            System.out.println("结果：抛 " + e.getClass().getSimpleName());
            System.out.println("注意异常名里有 Concurrent，但这是单线程！");
            System.out.println("它的真正含义是「集合在迭代期间被结构性修改了」，与多线程无关。");
        }
    }

    // ---------------------------------------------------- 2. 不抛异常但出错
    private static void silentBugCase() {
        System.out.println("\n=== 2. 更危险：删倒数第二个元素，不报错但漏删 ===");

        // 情况 A：要删的元素正好在倒数第二个位置
        List<String> a = new ArrayList<>(List.of("A", "B", "删", "删"));
        System.out.println("列表 " + a + "，删除所有 \"删\"");
        try {
            for (String s : a) {
                if ("删".equals(s)) {
                    a.remove(s);
                }
            }
            System.out.println("结果：" + a + "   <- 没抛异常，但只删掉一个！还剩一个没删");
        } catch (Exception e) {
            System.out.println("抛了 " + e.getClass().getSimpleName());
        }

        // 情况 B：下标 for 循环正序删除，同样漏删
        List<String> b = new ArrayList<>(List.of("删", "删", "A", "删", "删"));
        System.out.println("\n下标 for 正序删除，列表 " + b);
        for (int i = 0; i < b.size(); i++) {
            if ("删".equals(b.get(i))) {
                b.remove(i);                 // 删完后面元素左移，i++ 跳过了一个
            }
        }
        System.out.println("结果：" + b + "   <- 相邻的重复元素被跳过了，不报错");

        System.out.println("\n这两种才是真正要命的：测试数据凑巧的话，功能看起来完全正常。");
    }

    // -------------------------------------------------------- 3. 原理
    private static void whyItHappens() {
        System.out.println("\n=== 3. 原理：modCount 与 expectedModCount ===");
        System.out.println("ArrayList 内部有个字段 modCount，记录「结构被修改过多少次」。");
        System.out.println("add / remove / clear 都会让它 +1，set 不会（不改变结构）。");
        System.out.println();
        System.out.println("创建迭代器时，迭代器把当前 modCount 抄一份存为 expectedModCount。");
        System.out.println("之后每次 next() 都先检查：");
        System.out.println("    final void checkForComodification() {");
        System.out.println("        if (modCount != expectedModCount)");
        System.out.println("            throw new ConcurrentModificationException();");
        System.out.println("    }");
        System.out.println();
        System.out.println("直接调 list.remove() 只改 modCount，不改迭代器的 expectedModCount，");
        System.out.println("两个数一对不上就抛异常。");
        System.out.println();
        System.out.println("那为什么删倒数第二个不抛？看 hasNext 的实现：");
        System.out.println("    public boolean hasNext() { return cursor != size; }");
        System.out.println();
        System.out.println("走查 [A, B, 删, 删]：");
        System.out.println("  next() 返回 \"删\"（下标 2）后，cursor = 3，size = 4");
        System.out.println("  remove 之后 size 变成 3，列表是 [A, B, 删]");
        System.out.println("  hasNext() 判断 cursor(3) != size(3) -> false，循环直接结束");
        System.out.println("  -> 从没执行 next()，checkForComodification 根本没机会跑");
        System.out.println();
        System.out.println("所以「漏删」和「抛异常」是同一个 bug 的两种表现，取决于被删元素的位置。");
    }

    // -------------------------------------------------------- 4. 正确写法
    private static void correctWays() {
        System.out.println("\n=== 4. 五种正确写法 ===");

        // 方式 1：removeIf —— 首选
        List<String> l1 = sample();
        l1.removeIf(s -> "删".equals(s));
        System.out.println("1 removeIf（JDK 8+，首选）     : " + l1);

        // 方式 2：Iterator.remove —— 需要复杂逻辑时用
        List<String> l2 = sample();
        Iterator<String> it = l2.iterator();
        while (it.hasNext()) {
            if ("删".equals(it.next())) {
                it.remove();        // 它会同步更新 expectedModCount
            }
        }
        System.out.println("2 Iterator.remove()           : " + l2);

        // 方式 3：倒序下标循环 —— 删除后不影响未遍历部分的下标
        List<String> l3 = new ArrayList<>(List.of("删", "删", "A", "删", "删"));
        for (int i = l3.size() - 1; i >= 0; i--) {
            if ("删".equals(l3.get(i))) {
                l3.remove(i);
            }
        }
        System.out.println("3 倒序下标 for                 : " + l3 + "（原始 [删,删,A,删,删]，全删对了）");

        // 方式 4：Stream 过滤生成新列表 —— 不修改原列表
        List<String> origin = sample();
        List<String> l4 = origin.stream()
                .filter(s -> !"删".equals(s))
                .collect(Collectors.toList());
        System.out.println("4 Stream.filter 生成新列表     : " + l4 + "，原列表没动：" + origin);

        // 方式 5：ListIterator —— 遍历中还要 set / add 时用
        List<String> l5 = sample();
        ListIterator<String> lit = l5.listIterator();
        while (lit.hasNext()) {
            String s = lit.next();
            if ("删".equals(s)) {
                lit.remove();
            } else {
                lit.set(s.toLowerCase());    // 顺手改值
            }
        }
        System.out.println("5 ListIterator（可删可改）     : " + l5);

        System.out.println("\n怎么选：");
        System.out.println("  只是按条件删        -> removeIf，一行搞定");
        System.out.println("  删的同时要做别的事  -> Iterator / ListIterator");
        System.out.println("  不想动原列表        -> Stream.filter");
        System.out.println("  需要下标参与判断    -> 倒序 for");
    }

    // ------------------------------------------------- 5. COW 不抛异常
    private static void cowDoesNotThrow() {
        System.out.println("\n=== 5. CopyOnWriteArrayList 不抛 CME，但有别的问题 ===");
        List<String> cow = new CopyOnWriteArrayList<>(List.of("A", "B", "删", "C"));
        System.out.println("原始：" + cow);
        for (String s : cow) {
            if ("删".equals(s)) {
                cow.remove(s);          // 不抛异常
            }
        }
        System.out.println("遍历中删除后：" + cow + "   <- 删成功了，没抛异常");
        System.out.println("原因：它的迭代器拿的是一份数组快照，原列表怎么改都和快照无关。");

        List<String> cow2 = new CopyOnWriteArrayList<>(List.of("A", "B"));
        Iterator<String> it = cow2.iterator();
        cow2.add("C");                  // 迭代器创建后才添加
        StringBuilder seen = new StringBuilder();
        while (it.hasNext()) {
            seen.append(it.next()).append(" ");
        }
        System.out.println("\n但快照意味着看不到新数据：");
        System.out.println("  列表现在是 " + cow2 + "，而迭代器只遍历到：" + seen.toString().trim());

        try {
            Iterator<String> it2 = cow2.iterator();
            it2.next();
            it2.remove();
        } catch (UnsupportedOperationException e) {
            System.out.println("  并且 Iterator.remove() 直接不支持：UnsupportedOperationException");
            System.out.println("  （快照是只读的，改它没有意义）");
        }
    }

    // ------------------------------------------------- 6. add 一样会炸
    private static void alsoAppliesToAdd() {
        System.out.println("\n=== 6. 遍历中 add 同样会抛 CME ===");
        List<String> list = new ArrayList<>(List.of("A", "B"));
        try {
            for (String s : list) {
                if ("A".equals(s)) {
                    list.add("新增");
                }
            }
        } catch (Exception e) {
            System.out.println("遍历中 add -> " + e.getClass().getSimpleName());
        }

        System.out.println("\n但 set 不会，因为 set 不改变结构，modCount 不变：");
        List<String> list2 = new ArrayList<>(List.of("A", "B", "C"));
        for (int i = 0; i < list2.size(); i++) {
            list2.set(i, list2.get(i) + "!");
        }
        System.out.println("下标 for 里 set        -> " + list2 + "（安全）");

        List<String> list3 = new ArrayList<>(List.of("A", "B", "C"));
        list3.replaceAll(s -> s + "!");
        System.out.println("replaceAll             -> " + list3 + "（更推荐）");

        System.out.println("\n一句话：遍历中改【值】可以，改【结构】（增删）不行。");
    }
}
