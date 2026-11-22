import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;

/**
 * List 核心 API 一次过。
 * <p>
 * 按"增、删、改、查、批量、遍历"六类组织，每一类都打印出前后对比。
 */
public class ListApiDemo {

    public static void main(String[] args) {
        add();
        remove();
        update();
        query();
        batch();
        iterate();
    }

    // ------------------------------------------------------------------ 增
    private static void add() {
        System.out.println("=== 增 ===");
        List<String> list = new ArrayList<>();

        list.add("A");                    // 尾部追加，返回 boolean（List 恒为 true）
        list.add("B");
        list.add("C");
        System.out.println("add 三次          : " + list);

        list.add(1, "X");                 // 指定下标插入，原位置及之后的元素右移
        System.out.println("add(1, \"X\")       : " + list);

        list.addAll(List.of("D", "E"));   // 批量追加
        System.out.println("addAll            : " + list);

        list.addAll(0, List.of("头1", "头2"));  // 指定位置批量插入
        System.out.println("addAll(0, ...)    : " + list);

        // 下标合法范围：add 是 [0, size]，size 位置合法（等于尾部追加）
        list.add(list.size(), "尾");
        System.out.println("add(size(), ...)  : " + list);
        try {
            list.add(100, "越界");
        } catch (IndexOutOfBoundsException e) {
            System.out.println("add(100, ...)     : " + e.getClass().getSimpleName() + " -> " + e.getMessage());
        }
    }

    // ------------------------------------------------------------------ 删
    private static void remove() {
        System.out.println("\n=== 删 ===");
        List<String> list = new ArrayList<>(List.of("A", "B", "C", "B", "D"));
        System.out.println("原始              : " + list);

        String removed = list.remove(1);           // 按下标删，返回被删元素
        System.out.println("remove(1)         : " + list + "，返回被删的 " + removed);

        boolean ok = list.remove("B");             // 按对象删，返回是否删掉；只删第一个匹配
        System.out.println("remove(\"B\")       : " + list + "，返回 " + ok + "（只删第一个匹配项）");

        System.out.println("remove(\"不存在\")   : 返回 " + list.remove("不存在") + "（不抛异常）");

        list.removeIf(s -> s.compareTo("C") >= 0); // 条件删除，JDK 8+
        System.out.println("removeIf(>=C)     : " + list);

        list.clear();
        System.out.println("clear()           : " + list + "，isEmpty() = " + list.isEmpty());
    }

    // ------------------------------------------------------------------ 改
    private static void update() {
        System.out.println("\n=== 改 ===");
        List<String> list = new ArrayList<>(List.of("a", "b", "c"));

        String old = list.set(1, "B");             // 替换，返回旧值
        System.out.println("set(1, \"B\")       : " + list + "，返回旧值 " + old);

        list.replaceAll(String::toUpperCase);      // 全部替换，JDK 8+
        System.out.println("replaceAll(大写)   : " + list);

        // set 的下标范围是 [0, size-1]，不能等于 size
        try {
            list.set(list.size(), "X");
        } catch (IndexOutOfBoundsException e) {
            System.out.println("set(size(), ...)  : " + e.getClass().getSimpleName() + "（和 add 不同，set 不能用 size）");
        }
    }

    // ------------------------------------------------------------------ 查
    private static void query() {
        System.out.println("\n=== 查 ===");
        List<String> list = new ArrayList<>(List.of("A", "B", "C", "B"));
        System.out.println("列表              : " + list);
        System.out.println("get(2)            : " + list.get(2));
        System.out.println("size()            : " + list.size());
        System.out.println("isEmpty()         : " + list.isEmpty());
        System.out.println("contains(\"B\")     : " + list.contains("B"));
        System.out.println("indexOf(\"B\")      : " + list.indexOf("B") + "（第一次出现）");
        System.out.println("lastIndexOf(\"B\")  : " + list.lastIndexOf("B") + "（最后一次出现）");
        System.out.println("indexOf(\"Z\")      : " + list.indexOf("Z") + "（不存在返回 -1，不是异常）");
        System.out.println("subList(1, 3)     : " + list.subList(1, 3) + "（左闭右开，是视图不是拷贝！）");
    }

    // ------------------------------------------------------------------ 批量
    private static void batch() {
        System.out.println("\n=== 批量运算 ===");
        List<String> a = new ArrayList<>(List.of("A", "B", "C", "D"));
        List<String> b = List.of("C", "D", "E");

        List<String> t1 = new ArrayList<>(a);
        t1.retainAll(b);                      // 交集
        System.out.println("retainAll 交集     : " + t1);

        List<String> t2 = new ArrayList<>(a);
        t2.removeAll(b);                      // 差集
        System.out.println("removeAll 差集     : " + t2);

        List<String> t3 = new ArrayList<>(a);
        t3.addAll(b);                         // 并集（不去重）
        System.out.println("addAll 并集(不去重) : " + t3);

        System.out.println("containsAll       : " + a.containsAll(List.of("A", "B")));
        System.out.println("equals            : " + a.equals(List.of("A", "B", "C", "D"))
                + "（元素相同且顺序相同才相等，实现类不同也相等）");
    }

    // ------------------------------------------------------------------ 遍历
    private static void iterate() {
        System.out.println("\n=== 遍历的五种方式 ===");
        List<String> list = new ArrayList<>(List.of("A", "B", "C"));

        // 1. 普通 for：唯一能拿到下标的方式
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < list.size(); i++) {
            sb.append(i).append("->").append(list.get(i)).append(" ");
        }
        System.out.println("1 普通 for（有下标）  : " + sb);

        // 2. 增强 for：最常用，底层就是 Iterator
        sb = new StringBuilder();
        for (String s : list) {
            sb.append(s).append(" ");
        }
        System.out.println("2 增强 for（最常用）  : " + sb);

        // 3. Iterator：唯一能在遍历中安全删除的方式
        sb = new StringBuilder();
        Iterator<String> it = list.iterator();
        while (it.hasNext()) {
            sb.append(it.next()).append(" ");
        }
        System.out.println("3 Iterator（可删除）  : " + sb);

        // 4. ListIterator：能双向走，还能 set/add
        ListIterator<String> lit = list.listIterator(list.size());
        sb = new StringBuilder();
        while (lit.hasPrevious()) {
            sb.append(lit.previous()).append(" ");
        }
        System.out.println("4 ListIterator 倒序  : " + sb);

        // 5. forEach + Lambda
        final StringBuilder fb = new StringBuilder();      // lambda 捕获的变量必须是 final 或等效 final
        list.forEach(s -> fb.append(s).append(" "));
        System.out.println("5 forEach（函数式）  : " + fb);

        // JDK 21 新增的顺序集合方法
        System.out.println("\nJDK 21 SequencedCollection:");
        System.out.println("getFirst()        : " + list.getFirst() + "（以前要写 get(0)）");
        System.out.println("getLast()         : " + list.getLast() + "（以前要写 get(size()-1)）");
        System.out.println("reversed()        : " + list.reversed() + "（反转视图，不拷贝）");
    }
}
