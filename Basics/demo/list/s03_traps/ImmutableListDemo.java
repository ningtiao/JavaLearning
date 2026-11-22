import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * 不可变 List 的五种来源，以及它们之间的真实差别。
 * <p>
 * 关键区分：**不可变（immutable）** 和 **不可修改视图（unmodifiable view）** 不是一回事。
 * 前者的数据没人能改；后者只是你手上这个引用改不了，底层集合变了它照样跟着变。
 */
public class ImmutableListDemo {

    public static void main(String[] args) {
        listOf();
        unmodifiableIsOnlyAView();
        copyOf();
        streamToList();
        emptyAndSingleton();
        shallowImmutability();
        whyUseThem();
        summary();
    }

    /** 试一遍所有写操作，打印哪些被拒绝 */
    private static void tryAllWrites(String label, List<String> list) {
        System.out.println(label);
        System.out.println("  类型 : " + list.getClass().getSimpleName());
        System.out.println("  内容 : " + list);
        report("  add    ", () -> list.add("X"));
        report("  remove ", () -> list.remove(0));
        report("  set    ", () -> list.set(0, "X"));
        report("  clear  ", () -> list.clear());
        report("  sort   ", () -> list.sort(null));
        report("  removeIf", () -> list.removeIf(s -> true));
    }

    private static void report(String name, Runnable action) {
        try {
            action.run();
            System.out.println(name + " -> 允许");
        } catch (UnsupportedOperationException e) {
            System.out.println(name + " -> UnsupportedOperationException");
        } catch (RuntimeException e) {
            System.out.println(name + " -> " + e.getClass().getSimpleName());
        }
    }

    // ------------------------------------------------------- 1. List.of
    private static void listOf() {
        System.out.println("=== 1. List.of()：真正不可变（JDK 9+）===");
        tryAllWrites("List.of(\"A\", \"B\", \"C\")", List.of("A", "B", "C"));

        System.out.println("\n三个特性：");
        try {
            List.of("A", null, "C");
        } catch (NullPointerException e) {
            System.out.println("  a) 不允许 null 元素：List.of(\"A\", null) -> NullPointerException");
        }
        System.out.println("  b) 不保留对任何外部对象的引用，没有联动风险");
        System.out.println("  c) of 方法对 0~10 个参数各有一个固定参数的重载，");
        System.out.println("     11 个以上才走 of(E...) 可变参数，省掉一次数组分配");
        System.out.println("     返回的实现类只有两种（1~2 个元素用 List12，其余用 ListN）：");
        System.out.println("       List.of()      -> " + List.of().getClass().getSimpleName());
        System.out.println("       List.of(1)     -> " + List.of(1).getClass().getSimpleName());
        System.out.println("       List.of(1,2)   -> " + List.of(1, 2).getClass().getSimpleName());
        System.out.println("       List.of(1,2,3) -> " + List.of(1, 2, 3).getClass().getSimpleName());
        System.out.println("     List12 直接用两个字段存元素，连数组都不建，比 ArrayList 省很多");

        System.out.println("\ncontains(null) 也会抛异常，这点容易踩：");
        try {
            System.out.println(List.of("A").contains(null));
        } catch (NullPointerException e) {
            System.out.println("  List.of(\"A\").contains(null) -> NullPointerException");
            System.out.println("  （ArrayList 的 contains(null) 是正常返回 false 的）");
            System.out.println("  new ArrayList<>().contains(null) -> " + new ArrayList<>().contains(null));
        }
    }

    // --------------------------------- 2. unmodifiableList 只是一层壳
    private static void unmodifiableIsOnlyAView() {
        System.out.println("\n=== 2. Collections.unmodifiableList()：只是视图，不是不可变 ===");
        List<String> origin = new ArrayList<>(List.of("A", "B", "C"));
        List<String> view = Collections.unmodifiableList(origin);

        System.out.println("原列表：" + origin);
        System.out.println("视图  ：" + view);
        report("  view.add", () -> view.add("X"));

        origin.add("偷偷加的");       // 改原列表
        System.out.println("\n对原列表 origin.add(\"偷偷加的\") 之后：");
        System.out.println("  原列表 -> " + origin);
        System.out.println("  视图   -> " + view + "   <- 视图也变了！");
        System.out.println("\n所以把它当「不可变快照」返回给调用方是不安全的：");
        System.out.println("只要你自己还持有原列表的引用，数据随时可能变。");

        System.out.println("\n更糟的是遍历视图时改原列表，照样抛 CME：");
        try {
            for (String s : view) {
                if ("A".equals(s)) {
                    origin.add("再加一个");
                }
            }
        } catch (RuntimeException e) {
            System.out.println("  -> " + e.getClass().getSimpleName());
        }

        System.out.println("\n正确的防御性返回（两种）：");
        List<String> safe1 = List.copyOf(origin);
        List<String> safe2 = Collections.unmodifiableList(new ArrayList<>(origin));
        origin.add("又加");
        System.out.println("  List.copyOf(origin)                              -> " + safe1 + "（不受影响）");
        System.out.println("  unmodifiableList(new ArrayList<>(origin))        -> " + safe2 + "（不受影响）");
        System.out.println("  现在 origin 是 " + origin);
    }

    // ------------------------------------------------------- 3. List.copyOf
    private static void copyOf() {
        System.out.println("\n=== 3. List.copyOf()：拷贝 + 不可变（JDK 10+）===");
        List<String> origin = new ArrayList<>(List.of("A", "B"));
        List<String> copy = List.copyOf(origin);
        origin.add("C");
        System.out.println("原列表加了 C -> " + origin);
        System.out.println("copyOf 结果  -> " + copy + "   <- 没被影响，它是真拷贝");
        report("  copy.add", () -> copy.add("X"));

        System.out.println("\n一个优化细节：源本身已经不可变时，copyOf 直接返回原对象，不做拷贝");
        List<String> immutable = List.of("A", "B");
        System.out.println("  List.copyOf(List.of(...)) == 原对象 ? "
                + (List.copyOf(immutable) == immutable));
        System.out.println("  （安全，因为不可变对象共享没有风险）");

        try {
            List.copyOf(Arrays.asList("A", null));
        } catch (NullPointerException e) {
            System.out.println("\n  copyOf 同样不接受 null 元素 -> NullPointerException");
        }
    }

    // ------------------------------------------------- 4. Stream 的两种收集
    private static void streamToList() {
        System.out.println("\n=== 4. Stream 收集：toList() 与 Collectors.toList() 不同 ===");

        List<String> a = Stream.of("A", "B", "C").collect(Collectors.toList());
        System.out.println("collect(Collectors.toList())  -> 类型 " + a.getClass().getSimpleName());
        report("  可变性 add", () -> a.add("X"));
        System.out.println("  但文档只承诺「返回一个 List」，没承诺可变、也没承诺是 ArrayList");

        List<String> b = Stream.of("A", "B", "C").toList();
        System.out.println("\nstream().toList()（JDK 16+） -> 类型 " + b.getClass().getSimpleName());
        report("  可变性 add", () -> b.add("X"));
        System.out.println("  文档明确承诺不可变");

        List<String> c = Stream.of("A", "B", "C").collect(Collectors.toUnmodifiableList());
        System.out.println("\ncollect(toUnmodifiableList())（JDK 10+） -> 类型 " + c.getClass().getSimpleName());
        report("  可变性 add", () -> c.add("X"));

        System.out.println("\n一个差别：toList() 允许 null 元素，toUnmodifiableList() 不允许");
        List<String> withNull = Stream.of("A", null).toList();
        System.out.println("  Stream.of(\"A\", null).toList() -> " + withNull + "（可以）");
        try {
            Stream.of("A", (String) null).collect(Collectors.toUnmodifiableList());
        } catch (NullPointerException e) {
            System.out.println("  collect(toUnmodifiableList()) 遇到 null -> NullPointerException");
        }

        System.out.println("\n要可变列表就显式指定容器：");
        List<String> d = Stream.of("A", "B").collect(Collectors.toCollection(ArrayList::new));
        d.add("C");
        System.out.println("  collect(toCollection(ArrayList::new)) -> " + d + "（明确可变）");
    }

    // ------------------------------------------------ 5. 空列表与单元素列表
    private static void emptyAndSingleton() {
        System.out.println("\n=== 5. 空列表和单元素列表 ===");
        List<String> e1 = List.of();
        List<String> e2 = Collections.emptyList();
        System.out.println("List.of()                 -> " + e1 + "，类型 " + e1.getClass().getSimpleName());
        System.out.println("Collections.emptyList()   -> " + e2 + "，类型 " + e2.getClass().getSimpleName());
        System.out.println("emptyList() 每次返回同一个单例对象：" + (Collections.emptyList() == Collections.emptyList()));

        List<String> s1 = List.of("只有一个");
        List<String> s2 = Collections.singletonList("只有一个");
        System.out.println("\nList.of(x)                     -> " + s1);
        System.out.println("Collections.singletonList(x)   -> " + s2);
        System.out.println("两者 equals ? " + s1.equals(s2) + "（内容相同即相等，和实现类无关）");
        System.out.println("singletonList 允许 null："
                + Collections.singletonList(null));

        System.out.println("\n实用建议：方法返回空结果时返回 List.of()，不要返回 null。");
        System.out.println("调用方就不必写 if (result != null) 了，直接遍历，循环体执行 0 次。");
        int count = 0;
        for (String ignored : noResult()) {
            count++;
        }
        System.out.println("  遍历 noResult() 的次数：" + count + "（没有 NPE 风险）");
    }

    private static List<String> noResult() {
        return List.of();
    }

    // ------------------------------------------------- 6. 只是浅层不可变
    private static void shallowImmutability() {
        System.out.println("\n=== 6. 重要：不可变只保证「列表结构」，不保证「元素内容」 ===");
        StringBuilder sb1 = new StringBuilder("可变对象A");
        StringBuilder sb2 = new StringBuilder("可变对象B");
        List<StringBuilder> list = List.of(sb1, sb2);
        System.out.println("List.of(sb1, sb2) -> " + list);

        sb1.append("-被改了");          // 列表不可变，但元素自己可变
        System.out.println("执行 sb1.append(\"-被改了\") 之后：");
        System.out.println("  " + list + "   <- 列表内容变了，而且完全合法");

        System.out.println("\nList.of 保证的是：");
        System.out.println("  不能增删元素、不能把某个位置换成另一个对象");
        System.out.println("它不保证的是：");
        System.out.println("  元素对象自己不被修改");
        System.out.println();
        System.out.println("要做到真正的深层不可变，元素类型本身也必须不可变 ——");
        System.out.println("用 String、Integer、record、或者所有字段都 final 且不暴露可变引用的类。");

        record Point(int x, int y) { }
        List<Point> points = List.of(new Point(1, 2), new Point(3, 4));
        System.out.println("\n用 record 做元素：" + points + "   <- 这才是真正不可变的列表");
    }

    // -------------------------------------------------------- 7. 用处
    private static void whyUseThem() {
        System.out.println("\n=== 7. 为什么要用不可变 List ===");
        System.out.println("1 线程安全：不可变对象天然可以被多线程共享，不需要任何锁");
        System.out.println("2 防御性返回：别人拿到你的内部列表也改不了，封装不会被破坏");
        System.out.println("3 可以安全做 Map 的 key（前提是元素也不可变）");
        System.out.println("4 意图明确：读代码的人立刻知道这个列表不会变");
        System.out.println("5 更省内存：List.of 没有预留容量，不像 ArrayList 要留扩容空间");

        System.out.println("\n反面示例：暴露内部可变列表");
        var bad = new Object() {
            final List<String> items = new ArrayList<>(List.of("A", "B"));

            List<String> getItems() {
                return items;               // 直接把内部引用交出去
            }
        };
        bad.getItems().clear();             // 外部可以清空你的内部状态
        System.out.println("  外部调用 getItems().clear() 后，内部变成 " + bad.items);

        var good = new Object() {
            final List<String> items = new ArrayList<>(List.of("A", "B"));

            List<String> getItems() {
                return List.copyOf(items);  // 返回不可变拷贝
            }
        };
        try {
            good.getItems().clear();
        } catch (UnsupportedOperationException e) {
            System.out.println("  改成 List.copyOf 后，外部 clear() -> UnsupportedOperationException");
            System.out.println("  内部仍是 " + good.items);
        }
    }

    // -------------------------------------------------------- 速查表
    private static void summary() {
        System.out.println("\n=== 速查表 ===");
        System.out.println("| 写法                                | add/remove | set  | 拷贝数据 | 允许 null |");
        System.out.println("|-------------------------------------|------------|------|----------|-----------|");
        System.out.println("| new ArrayList<>()                   | 可以       | 可以 | -        | 可以      |");
        System.out.println("| Arrays.asList(...)                  | 抛异常     | 可以 | 不拷贝   | 可以      |");
        System.out.println("| List.of(...)                        | 抛异常     | 抛异常| 拷贝    | 不可以    |");
        System.out.println("| List.copyOf(src)                    | 抛异常     | 抛异常| 拷贝    | 不可以    |");
        System.out.println("| Collections.unmodifiableList(src)   | 抛异常     | 抛异常| 不拷贝  | 看源列表  |");
        System.out.println("| stream().toList()                   | 抛异常     | 抛异常| 拷贝    | 可以      |");
        System.out.println("| collect(Collectors.toList())        | 当前可以   | 可以 | 拷贝    | 可以      |");
        System.out.println("| collect(toUnmodifiableList())       | 抛异常     | 抛异常| 拷贝    | 不可以    |");
        System.out.println();
        System.out.println("默认选择：");
        System.out.println("  要可变 -> new ArrayList<>()");
        System.out.println("  要常量 -> List.of()");
        System.out.println("  对外返回快照 -> List.copyOf()");
    }
}
