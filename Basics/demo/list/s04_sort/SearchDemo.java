import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 查找：contains / indexOf 依赖 equals，binarySearch 依赖有序。
 * <p>
 * 核心认知：List 的查找全都靠 equals() 逐个比。
 * 元素类没重写 equals，所有查找方法都会"查不到"。
 */
public class SearchDemo {

    /** 没重写 equals 的类 */
    static class BadUser {
        final String name;

        BadUser(String name) {
            this.name = name;
        }

        @Override
        public String toString() {
            return "BadUser(" + name + ")";
        }
    }

    /** 手写 equals/hashCode */
    static class GoodUser {
        final String name;

        GoodUser(String name) {
            this.name = name;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) {
                return true;
            }
            if (!(o instanceof GoodUser other)) {
                return false;
            }
            return Objects.equals(name, other.name);
        }

        @Override
        public int hashCode() {
            return Objects.hash(name);
        }

        @Override
        public String toString() {
            return "GoodUser(" + name + ")";
        }
    }

    /** record 自动生成 equals/hashCode/toString */
    record RecordUser(String name) { }

    public static void main(String[] args) {
        equalsMatters();
        findByCondition();
        binarySearch();
        binarySearchOnLinkedList();
        indexAndFrequency();
        buildIndexForRepeatedLookup();
    }

    // ------------------------------------------------ 1. 查找依赖 equals
    private static void equalsMatters() {
        System.out.println("=== 1. 没重写 equals，contains 一定找不到 ===");

        List<BadUser> bad = new ArrayList<>(List.of(new BadUser("张三")));
        System.out.println("列表 " + bad);
        System.out.println("  contains(new BadUser(\"张三\")) = " + bad.contains(new BadUser("张三"))
                + "   <- 明明内容一样，却是 false");
        System.out.println("  indexOf(new BadUser(\"张三\"))  = " + bad.indexOf(new BadUser("张三")));
        System.out.println("  原因：Object.equals 比的是内存地址，两个 new 出来的对象地址不同");
        System.out.println("  contains(列表里那个对象本身)   = " + bad.contains(bad.get(0)) + "（同一个对象才 true）");

        List<GoodUser> good = new ArrayList<>(List.of(new GoodUser("张三")));
        System.out.println("\n手写 equals 的 GoodUser：");
        System.out.println("  contains(new GoodUser(\"张三\")) = " + good.contains(new GoodUser("张三")));
        System.out.println("  remove(new GoodUser(\"张三\"))   = " + good.remove(new GoodUser("张三"))
                + "，列表变成 " + good);

        List<RecordUser> rec = new ArrayList<>(List.of(new RecordUser("张三")));
        System.out.println("\nrecord 自动有 equals：");
        System.out.println("  contains(new RecordUser(\"张三\")) = " + rec.contains(new RecordUser("张三")));
        System.out.println("  这是 record 做 DTO/VO 的一大好处，省掉样板代码还不会漏写");

        System.out.println("\n受影响的方法（全都靠 equals）：");
        System.out.println("  contains / containsAll / indexOf / lastIndexOf");
        System.out.println("  remove(Object) / removeAll / retainAll");
        System.out.println("  List.equals / Collections.frequency / Collections.disjoint");
        System.out.println("\n所以：只要一个类的对象会被放进集合，就必须同时重写 equals 和 hashCode。");
    }

    // ---------------------------------------------------- 2. 按条件查找
    private static void findByCondition() {
        System.out.println("\n=== 2. 按条件查找（equals 只能查「完全相等」）===");
        record Product(String name, String category, double price) {
            @Override
            public String toString() {
                return name + "/" + category + "/" + price;
            }
        }
        List<Product> list = new ArrayList<>(List.of(
                new Product("键盘", "电子", 299),
                new Product("鼠标", "电子", 89),
                new Product("水杯", "日用", 39),
                new Product("显示器", "电子", 1299)));
        System.out.println("列表：");
        list.forEach(p -> System.out.println("  " + p));

        Optional<Product> first = list.stream()
                .filter(p -> p.price() > 100)
                .findFirst();
        System.out.println("\n找第一个价格 > 100 的：" + first.orElse(null));
        System.out.println("  用 Optional 包着，避免 null 判断遗漏");
        System.out.println("  orElse / orElseGet / orElseThrow / ifPresent 按需选");

        List<Product> all = list.stream().filter(p -> "电子".equals(p.category())).toList();
        System.out.println("\n找全部电子类：" + all.size() + " 个 -> " + all);

        boolean any = list.stream().anyMatch(p -> p.price() > 1000);
        boolean none = list.stream().noneMatch(p -> p.price() < 0);
        boolean allPositive = list.stream().allMatch(p -> p.price() > 0);
        System.out.println("\nanyMatch(>1000)   = " + any);
        System.out.println("noneMatch(<0)     = " + none);
        System.out.println("allMatch(>0)      = " + allPositive);
        System.out.println("  这三个是短路操作，找到结论就停，不会遍历完");

        Optional<Product> cheapest = list.stream().min(Comparator.comparingDouble(Product::price));
        Optional<Product> expensive = list.stream().max(Comparator.comparingDouble(Product::price));
        System.out.println("\n最便宜：" + cheapest.orElseThrow());
        System.out.println("最贵  ：" + expensive.orElseThrow());

        System.out.println("\n找不到时的行为对比：");
        System.out.println("  indexOf 找不到          -> 返回 -1");
        System.out.println("  stream().findFirst()    -> 返回 Optional.empty()");
        System.out.println("  " + list.stream().filter(p -> p.price() > 99999).findFirst());
        System.out.println("  Optional 的好处是编译器强迫你处理「没找到」的情况");
    }

    // ------------------------------------------------------ 3. binarySearch
    private static void binarySearch() {
        System.out.println("\n=== 3. Collections.binarySearch：必须先排序 ===");
        List<Integer> sorted = new ArrayList<>(List.of(10, 20, 30, 40, 50));
        System.out.println("有序列表：" + sorted);
        System.out.println("  binarySearch(30) = " + Collections.binarySearch(sorted, 30) + "（下标 2）");
        System.out.println("  binarySearch(35) = " + Collections.binarySearch(sorted, 35));
        System.out.println("    找不到时返回 -(插入点) - 1，这里 35 该插在下标 3，所以返回 -4");
        System.out.println("    想算插入点：insertPoint = -(返回值) - 1 = " + (-(-4) - 1));

        List<Integer> unsorted = new ArrayList<>(List.of(30, 10, 50, 20, 40));
        System.out.println("\n无序列表：" + unsorted);
        System.out.println("  binarySearch(30) = " + Collections.binarySearch(unsorted, 30)
                + "   <- 结果不可预期，不抛异常！");
        System.out.println("  binarySearch(10) = " + Collections.binarySearch(unsorted, 10)
                + "   <- 明明在下标 1");
        System.out.println("  这是 binarySearch 最大的坑：列表无序时它安静地返回错误答案。");

        System.out.println("\n用自定义 Comparator 时，排序和查找必须用【同一个】Comparator：");
        record P(String n, int v) {
            @Override
            public String toString() {
                return n + v;
            }
        }
        List<P> list = new ArrayList<>(List.of(new P("a", 3), new P("b", 1), new P("c", 2)));
        Comparator<P> byV = Comparator.comparingInt(P::v);
        list.sort(byV);
        System.out.println("  按 v 排序后：" + list);
        int idx = Collections.binarySearch(list, new P("任意", 2), byV);
        System.out.println("  binarySearch(v=2, byV) = " + idx + "（只比 v，n 是什么都行）");
        int wrongIdx = Collections.binarySearch(list, new P("任意", 2), Comparator.comparing(P::n));
        System.out.println("  换成 byName 去查       = " + wrongIdx + "   <- 比较器不一致，结果没意义");

        System.out.println("\n什么时候值得用 binarySearch？");
        System.out.println("  列表本来就有序 + 查找次数多：O(log n) 比 indexOf 的 O(n) 快得多");
        System.out.println("  如果为了查一次而专门排序（O(n log n)），不如直接 indexOf");
    }

    // -------------------------------------------- 4. LinkedList 上的二分
    private static void binarySearchOnLinkedList() {
        System.out.println("\n=== 4. 在 LinkedList 上做二分查找，等于白搭 ===");
        int n = 100_000;
        List<Integer> array = new ArrayList<>();
        List<Integer> linked = new LinkedList<>();
        for (int i = 0; i < n; i++) {
            array.add(i);
            linked.add(i);
        }

        long t1 = System.nanoTime();
        int found1 = 0;
        for (int i = 0; i < 10_000; i++) {
            found1 += Collections.binarySearch(array, n - 1);
        }
        long arrayCost = System.nanoTime() - t1;

        long t2 = System.nanoTime();
        int found2 = 0;
        for (int i = 0; i < 10_000; i++) {
            found2 += Collections.binarySearch(linked, n - 1);
        }
        long linkedCost = System.nanoTime() - t2;

        System.out.printf("1 万次 binarySearch（%d 个元素，校验 %d/%d）：%n", n, found1, found2);
        System.out.printf("  ArrayList  : %5d ms%n", arrayCost / 1_000_000);
        System.out.printf("  LinkedList : %5d ms%n", linkedCost / 1_000_000);
        System.out.println("  （LinkedList 不支持随机访问，binarySearch 会改用迭代器逐步走，");
        System.out.println("   每次「跳转」都要实际走过去，优势全没了）");
        System.out.println("  判断依据是 list instanceof RandomAccess：");
        System.out.println("    ArrayList  implements RandomAccess ? " + (array instanceof java.util.RandomAccess));
        System.out.println("    LinkedList implements RandomAccess ? " + (linked instanceof java.util.RandomAccess));
        System.out.println("  RandomAccess 是个空标记接口，专门给这类算法做分支判断用。");
    }

    // ----------------------------------------------- 5. 下标与出现次数
    private static void indexAndFrequency() {
        System.out.println("\n=== 5. 几个实用工具方法 ===");
        List<String> list = new ArrayList<>(List.of("A", "B", "A", "C", "A"));
        System.out.println("列表：" + list);
        System.out.println("  indexOf(\"A\")                     = " + list.indexOf("A"));
        System.out.println("  lastIndexOf(\"A\")                 = " + list.lastIndexOf("A"));
        System.out.println("  Collections.frequency(list, \"A\") = " + Collections.frequency(list, "A"));
        System.out.println("  Collections.disjoint(list, List.of(\"X\")) = "
                + Collections.disjoint(list, List.of("X")) + "（没有交集返回 true）");
        System.out.println("  Collections.indexOfSubList(list, List.of(\"A\",\"C\")) = "
                + Collections.indexOfSubList(list, List.of("A", "C")) + "（查子序列位置）");

        System.out.println("\n找出所有匹配的下标（没有现成方法，自己写）：");
        List<Integer> indexes = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            if ("A".equals(list.get(i))) {
                indexes.add(i);
            }
        }
        System.out.println("  \"A\" 出现在下标 " + indexes);

        System.out.println("\n统计每个元素的出现次数：");
        Map<String, Long> counts = list.stream()
                .collect(Collectors.groupingBy(s -> s, Collectors.counting()));
        System.out.println("  groupingBy + counting -> " + counts);
    }

    // ------------------------------------------- 6. 高频查找要建索引
    private static void buildIndexForRepeatedLookup() {
        System.out.println("\n=== 6. 反复按 key 查找，就别用 List 了 ===");
        record User(long id, String name) { }
        List<User> users = new ArrayList<>();
        for (int i = 0; i < 50_000; i++) {
            users.add(new User(i, "用户" + i));
        }
        long targetId = 49_999;

        long t1 = System.nanoTime();
        User found = null;
        for (int i = 0; i < 2000; i++) {
            found = users.stream().filter(u -> u.id() == targetId).findFirst().orElse(null);
        }
        long listCost = System.nanoTime() - t1;

        Map<Long, User> index = users.stream()
                .collect(Collectors.toMap(User::id, u -> u, (a, b) -> a, HashMap::new));
        long t2 = System.nanoTime();
        User found2 = null;
        for (int i = 0; i < 2000; i++) {
            found2 = index.get(targetId);
        }
        long mapCost = System.nanoTime() - t2;

        System.out.printf("在 %d 个用户里按 id 查找，重复 2000 次：%n", users.size());
        System.out.printf("  List + stream().filter : %5d ms  （找到 %s）%n", listCost / 1_000_000, found);
        System.out.printf("  先建 Map 再 get         : %5d ms  （找到 %s）%n", mapCost / 1_000_000, found2);
        System.out.println("\n建 Map 本身是 O(n)，所以判断标准是查找次数：");
        System.out.println("  只查 1~2 次  -> 直接遍历，建索引不值得");
        System.out.println("  查很多次     -> 先 toMap 建索引，之后每次 O(1)");
        System.out.println("\n这是 N+1 查询之外，循环里最常见的性能问题：");
        System.out.println("  for (Order o : orders) {                         // 1000 个订单");
        System.out.println("      User u = users.stream()                      // 每次都全表扫 5 万");
        System.out.println("              .filter(x -> x.id() == o.userId())");
        System.out.println("              .findFirst().orElse(null);");
        System.out.println("  }");
        System.out.println("改成循环外先 Map<Long, User> index = users.stream().collect(toMap(...))，");
        System.out.println("循环里 index.get(o.userId())，复杂度从 O(n*m) 降到 O(n+m)。");
    }
}
