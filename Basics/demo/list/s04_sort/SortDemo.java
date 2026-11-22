import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * List 排序：Comparable、Comparator、多字段、稳定性，以及两个真实的坑。
 */
public class SortDemo {

    /** 实现 Comparable 定义"天然顺序" */
    record Student(String name, int score, int age) implements Comparable<Student> {
        @Override
        public int compareTo(Student o) {
            return Integer.compare(this.score, o.score);     // 天然顺序：按分数升序
        }

        @Override
        public String toString() {
            return name + "(" + score + "分," + age + "岁)";
        }
    }

    public static void main(String[] args) {
        naturalOrder();
        comparator();
        multiField();
        nullsAndReverse();
        threeWaysToSort();
        trapSubtraction();
        trapImmutable();
        stability();
        contractViolation();
    }

    private static List<Student> students() {
        return new ArrayList<>(List.of(
                new Student("张三", 85, 20),
                new Student("李四", 92, 19),
                new Student("王五", 85, 22),
                new Student("赵六", 78, 21),
                new Student("孙七", 92, 20)));
    }

    // ------------------------------------------------------ 1. Comparable
    private static void naturalOrder() {
        System.out.println("=== 1. Comparable：给类定义一个天然顺序 ===");
        List<Student> list = students();
        System.out.println("排序前：" + list);

        Collections.sort(list);                 // 用 compareTo
        System.out.println("Collections.sort(list)：" + list);

        List<Student> l2 = students();
        l2.sort(null);                          // 传 null 表示用自然顺序
        System.out.println("list.sort(null)      ：" + l2);

        System.out.println("\ncompareTo 的约定：");
        System.out.println("  this < o  返回负数");
        System.out.println("  this == o 返回 0");
        System.out.println("  this > o  返回正数");
        System.out.println("具体返回 -1 还是 -100 不重要，只看符号。");

        System.out.println("\n没实现 Comparable 的类直接 sort 会在运行时抛 ClassCastException：");
        record Plain(String v) { }
        List<Object> plain = new ArrayList<>(List.of(new Plain("a"), new Plain("b")));
        try {
            plain.sort(null);
        } catch (ClassCastException e) {
            System.out.println("  -> ClassCastException（编译期不报错，运行时才炸）");
        }

        System.out.println("\nString、Integer 等常用类都实现了 Comparable：");
        List<String> names = new ArrayList<>(List.of("banana", "Apple", "aardvark"));
        System.out.println("  原始顺序：" + names);
        names.sort(null);
        System.out.println("  String 自然顺序（按 Unicode 码点）：" + names);
        System.out.println("  'A' = 65，'a' = 97，所以所有大写开头的都排在小写前面");
        names.sort(String.CASE_INSENSITIVE_ORDER);
        System.out.println("  String.CASE_INSENSITIVE_ORDER   ：" + names + "（符合人的直觉）");
    }

    // ------------------------------------------------------ 2. Comparator
    private static void comparator() {
        System.out.println("\n=== 2. Comparator：临时指定另一种顺序 ===");
        List<Student> list = students();

        list.sort(Comparator.comparingInt(Student::age));
        System.out.println("按年龄升序              ：" + list);

        list.sort(Comparator.comparingInt(Student::score).reversed());
        System.out.println("按分数降序              ：" + list);

        list.sort(Comparator.comparing(Student::name));
        System.out.println("按姓名（Unicode）       ：" + list);

        list.sort(Comparator.comparing(Student::name, java.text.Collator.getInstance(java.util.Locale.CHINA)));
        System.out.println("按姓名（中文拼音 Collator）：" + list);

        System.out.println("\n写法演进：");
        System.out.println("  JDK 7  : new Comparator<Student>() { public int compare(a, b) {...} }");
        System.out.println("  JDK 8  : (a, b) -> Integer.compare(a.score(), b.score())");
        System.out.println("  更好   : Comparator.comparingInt(Student::score)");
        System.out.println();
        System.out.println("comparing 和 comparingInt 的区别：");
        System.out.println("  comparing(Student::score)      —— 返回 Integer，每次比较都要装箱");
        System.out.println("  comparingInt(Student::score)   —— 返回 int，无装箱，优先用这个");
        System.out.println("  对应还有 comparingLong / comparingDouble");
    }

    // ------------------------------------------------------- 3. 多字段排序
    private static void multiField() {
        System.out.println("\n=== 3. 多字段排序：thenComparing ===");
        List<Student> list = students();

        list.sort(Comparator.comparingInt(Student::score).reversed()
                .thenComparingInt(Student::age));
        System.out.println("分数降序，同分按年龄升序：");
        list.forEach(s -> System.out.println("  " + s));

        System.out.println("\n注意 reversed() 的位置决定了反转范围：");
        List<Student> a = students();
        a.sort(Comparator.comparingInt(Student::score).thenComparingInt(Student::age).reversed());
        System.out.println("  A: comparing(score).thenComparing(age).reversed()");
        System.out.println("     " + a);
        System.out.println("     -> reversed 作用在【整个组合比较器】上，两个字段都反了");

        List<Student> b = students();
        b.sort(Comparator.comparingInt(Student::score).reversed().thenComparingInt(Student::age));
        System.out.println("  B: comparing(score).reversed().thenComparing(age)");
        System.out.println("     " + b);
        System.out.println("     -> 只有 score 反了，age 仍是升序");
        System.out.println("\n要「分数降、年龄升」必须用 B 的写法，或者");
        System.out.println("     comparingInt(s -> -s.score()).thenComparingInt(Student::age)");
    }

    // ----------------------------------------------------- 4. null 与反转
    private static void nullsAndReverse() {
        System.out.println("\n=== 4. 处理 null 元素与 null 字段 ===");
        List<String> list = new ArrayList<>(List.of("B", "A"));
        list.add(null);
        list.add("C");
        System.out.println("列表：" + list);

        try {
            list.sort(Comparator.naturalOrder());
        } catch (NullPointerException e) {
            System.out.println("naturalOrder()                     -> NullPointerException");
        }

        List<String> a = new ArrayList<>(list);
        a.sort(Comparator.nullsFirst(Comparator.naturalOrder()));
        System.out.println("nullsFirst(naturalOrder())         -> " + a);

        List<String> b = new ArrayList<>(list);
        b.sort(Comparator.nullsLast(Comparator.naturalOrder()));
        System.out.println("nullsLast(naturalOrder())          -> " + b);

        System.out.println("\n字段可能为 null 时（不是元素为 null）：");
        record Item(String name, Integer price) {
            @Override
            public String toString() {
                return name + ":" + price;
            }
        }
        List<Item> items = new ArrayList<>(List.of(
                new Item("A", 30), new Item("B", null), new Item("C", 10)));
        System.out.println("  " + items);
        try {
            items.sort(Comparator.comparing(Item::price));
        } catch (NullPointerException e) {
            System.out.println("  comparing(Item::price) -> NullPointerException");
        }
        items.sort(Comparator.comparing(Item::price, Comparator.nullsLast(Comparator.naturalOrder())));
        System.out.println("  comparing(Item::price, nullsLast(naturalOrder())) -> " + items);
    }

    // ------------------------------------------------------ 5. 三种排序入口
    private static void threeWaysToSort() {
        System.out.println("\n=== 5. 三种排序入口的区别 ===");
        List<Integer> origin = new ArrayList<>(List.of(3, 1, 2));

        List<Integer> a = new ArrayList<>(origin);
        Collections.sort(a);
        System.out.println("Collections.sort(list)      -> " + a + "  原地排序，JDK 1.2 老 API");

        List<Integer> b = new ArrayList<>(origin);
        b.sort(Comparator.naturalOrder());
        System.out.println("list.sort(cmp)              -> " + b + "  原地排序，JDK 8+，推荐");

        List<Integer> c = origin.stream().sorted().toList();
        System.out.println("stream().sorted().toList()  -> " + c + "  生成新列表，原列表不变："
                + origin);

        System.out.println("\nCollections.sort 内部就是调 list.sort(c)，两者等价。");
        System.out.println("新代码一律用 list.sort(...)，少一个工具类依赖。");

        System.out.println("\n反转和打乱：");
        List<Integer> d = new ArrayList<>(List.of(1, 2, 3, 4, 5));
        Collections.reverse(d);
        System.out.println("  Collections.reverse(d)   -> " + d + "（原地反转）");
        System.out.println("  d.reversed()             -> " + d.reversed() + "（JDK 21，返回视图不改原列表）");
        Collections.shuffle(d, new java.util.Random(42));
        System.out.println("  Collections.shuffle(d, new Random(42)) -> " + d + "（固定种子，结果可复现）");
        System.out.println("  Collections.max/min      -> max=" + Collections.max(d) + "，min=" + Collections.min(d));
    }

    // ------------------------------------------------------- 6. 相减的坑
    private static void trapSubtraction() {
        System.out.println("\n=== 6. 坑一：用相减实现 compare，大数时溢出 ===");
        System.out.println("常见写法：(a, b) -> a - b");
        System.out.println("问题：两个 int 相减可能溢出，符号就反了。\n");

        int big = Integer.MAX_VALUE;
        int small = -10;
        System.out.println("  a = " + big + "，b = " + small);
        System.out.println("  a - b              = " + (big - small) + "   <- 溢出成负数，判断为 a < b，错！");
        System.out.println("  Integer.compare(a,b) = " + Integer.compare(big, small) + "   <- 正确");

        List<Integer> wrong = new ArrayList<>(List.of(Integer.MAX_VALUE, -10, 0, Integer.MIN_VALUE));
        List<Integer> right = new ArrayList<>(wrong);
        wrong.sort((x, y) -> x - y);
        right.sort(Integer::compare);
        System.out.println("\n  列表 [MAX, -10, 0, MIN] 排序：");
        System.out.println("    用 (x,y) -> x - y        : " + wrong + "   <- 顺序是错的");
        System.out.println("    用 Integer::compare      : " + right + "   <- 正确");

        System.out.println("\n永远用这些，不要手写减法：");
        System.out.println("  Integer.compare(a, b) / Long.compare / Double.compare");
        System.out.println("  Comparator.comparingInt(...) —— 它内部就是 Integer.compare");
        System.out.println();
        System.out.println("顺带：Double 不能用相减，也不能直接用 < >，因为有 NaN 和 ±0.0。");
        System.out.println("  Double.compare(0.0, -0.0)  = " + Double.compare(0.0, -0.0) + "（认为 0.0 > -0.0）");
        System.out.println("  Double.compare(Double.NaN, 1.0) = " + Double.compare(Double.NaN, 1.0)
                + "（认为 NaN 最大）");
    }

    // ---------------------------------------------------- 7. 不可变列表排序
    private static void trapImmutable() {
        System.out.println("\n=== 7. 坑二：对不可变列表排序 ===");
        List<Integer> immutable = List.of(3, 1, 2);
        try {
            immutable.sort(null);
        } catch (UnsupportedOperationException e) {
            System.out.println("List.of(3,1,2).sort(null)      -> UnsupportedOperationException");
        }

        List<Integer> asList = java.util.Arrays.asList(3, 1, 2);
        asList.sort(null);
        System.out.println("Arrays.asList(3,1,2).sort(null) -> " + asList + "   <- 这个可以！");
        System.out.println("  因为排序只是 set 每个位置，不改变长度，而 asList 支持 set。");

        System.out.println("\n要排不可变列表，先拷贝或走 Stream：");
        System.out.println("  new ArrayList<>(immutable) 之后 sort -> " + sortedCopy(immutable));
        System.out.println("  immutable.stream().sorted().toList() -> " + immutable.stream().sorted().toList());
    }

    private static List<Integer> sortedCopy(List<Integer> src) {
        List<Integer> copy = new ArrayList<>(src);
        copy.sort(null);
        return copy;
    }

    // -------------------------------------------------------- 8. 稳定性
    private static void stability() {
        System.out.println("\n=== 8. 稳定排序：相等元素的原有顺序被保留 ===");
        List<Student> list = new ArrayList<>(List.of(
                new Student("第一个85", 85, 20),
                new Student("第一个92", 92, 19),
                new Student("第二个85", 85, 22),
                new Student("第二个92", 92, 21)));
        System.out.println("排序前：");
        list.forEach(s -> System.out.println("  " + s));

        list.sort(Comparator.comparingInt(Student::score));
        System.out.println("按分数排序后：");
        list.forEach(s -> System.out.println("  " + s));
        System.out.println("两个 85 分的相对顺序没变，两个 92 分也没变 —— 这就是稳定。");

        System.out.println("\nList.sort 用的是 TimSort，保证稳定。");
        System.out.println("Arrays.sort 对【对象数组】用 TimSort（稳定），");
        System.out.println("对【基本类型数组】用双轴快排（不稳定，但基本类型没有「相等但不同」的概念）。");
        System.out.println();
        System.out.println("稳定性的实用价值：可以分多次排序来实现多字段排序。");
        List<Student> multi = students();
        multi.sort(Comparator.comparingInt(Student::age));              // 先按次要字段
        multi.sort(Comparator.comparingInt(Student::score).reversed()); // 再按主要字段
        System.out.println("  先排 age 再排 score（降）：");
        multi.forEach(s -> System.out.println("    " + s));
        System.out.println("  效果等同于 comparing(score).reversed().thenComparing(age)");
    }

    // -------------------------------------------------- 9. 比较器契约
    private static void contractViolation() {
        System.out.println("\n=== 9. 比较器契约被破坏时的报错 ===");
        System.out.println("Comparator 必须满足三条：");
        System.out.println("  1 反对称：compare(a,b) 和 compare(b,a) 符号相反");
        System.out.println("  2 传递性：a>b 且 b>c，则 a>c");
        System.out.println("  3 相等传递：a==b，则 compare(a,c) 和 compare(b,c) 结果相同");
        System.out.println();
        System.out.println("违反后 TimSort 可能抛：");
        System.out.println("  IllegalArgumentException: Comparison method violates its general contract!");
        System.out.println("注意元素少于 32 个时走插入排序，不检查契约，所以小列表不报错 —— ");
        System.out.println("这类 bug 往往只在数据量大了之后才暴露。");

        System.out.println("\n实际项目里最常见的违规写法就一个：");
        System.out.println("    (a, b) -> a.getScore() > b.getScore() ? 1 : -1");
        System.out.println("  相等时它返回 -1，违反了「相等必须返回 0」。");
        System.out.println("  同时也违反反对称性：compare(a, a) 返回 -1，而不是 0。");

        // 实测：元素个数少时不报错，多了才报错
        System.out.println("\n实测（值在 0~9 之间随机，故意制造大量重复元素）：");
        for (int n : new int[]{20, 100, 1000}) {
            int fail = 0;
            String msg = "";
            for (int trial = 0; trial < 20; trial++) {
                List<Integer> list = new ArrayList<>();
                java.util.Random rnd = new java.util.Random(trial);
                for (int i = 0; i < n; i++) {
                    list.add(rnd.nextInt(10));
                }
                try {
                    list.sort((a, b) -> a > b ? 1 : -1);      // 违规比较器
                } catch (IllegalArgumentException e) {
                    fail++;
                    msg = e.getMessage();
                }
            }
            System.out.printf("  %4d 个元素，跑 20 次：%2d 次抛异常%s%n",
                    n, fail, msg.isEmpty() ? "" : "  -> " + msg);
        }
        System.out.println("\n可以看到：20 个元素时一次都不报，1000 个元素时次次都报。");
        System.out.println("这就是为什么这类 bug 总是在开发环境测不出来、上线后数据量涨上去才爆。");
        System.out.println("\n修法：改成 Integer.compare(a.getScore(), b.getScore())");
        System.out.println("或者直接用 Comparator.comparingInt(X::getScore)。");
    }
}
