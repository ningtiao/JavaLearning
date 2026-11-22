import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * remove 的重载陷阱：List&lt;Integer&gt; 上 remove(1) 和 remove(Integer.valueOf(1)) 完全不同。
 * <p>
 * List 接口有两个 remove：
 * - remove(int index)      按下标删
 * - remove(Object o)       按元素删
 * 当元素类型是 Integer 时，这两个方法的调用会非常容易搞混。
 */
public class RemoveOverloadDemo {

    public static void main(String[] args) {
        theTrap();
        howToDisambiguate();
        indexOutOfBounds();
        sameForIndexOf();
        removeAllTrap();
        nullHandling();
        checklist();
    }

    // ---------------------------------------------------------------- 陷阱
    private static void theTrap() {
        System.out.println("=== 1. 同样写 remove(1)，结果完全不同 ===");

        List<String> strList = new ArrayList<>(List.of("10", "20", "30"));
        List<Integer> intList = new ArrayList<>(List.of(10, 20, 30));
        System.out.println("List<String>  : " + strList);
        System.out.println("List<Integer> : " + intList);

        strList.remove("20");       // 参数是 String，只能匹配 remove(Object)
        System.out.println("\nstrList.remove(\"20\") -> " + strList + "（按元素删，符合预期）");

        intList.remove(1);          // 参数是 int 字面量，精确匹配 remove(int)
        System.out.println("intList.remove(1)    -> " + intList
                + "（按【下标】删，删掉了 20，不是删值为 1 的元素）");

        System.out.println("\n编译器的选择规则：重载决议优先选「不需要装箱」的那个。");
        System.out.println("  remove(1)                  -> int 精确匹配 remove(int index)");
        System.out.println("  remove(Integer.valueOf(1)) -> 引用类型，匹配 remove(Object o)");
        System.out.println();
        System.out.println("这个坑的危险之处：代码能编译、能运行、不报错，只是删错了元素。");
    }

    // ------------------------------------------------------------ 怎么区分
    private static void howToDisambiguate() {
        System.out.println("\n=== 2. 想按值删，有四种写法 ===");

        System.out.println("列表都是 [10, 20, 30]，目标：删掉值为 10 的元素\n");

        List<Integer> l1 = fresh();
        l1.remove(Integer.valueOf(10));
        System.out.println("1 remove(Integer.valueOf(10))  -> " + l1 + "   （最清晰，推荐）");

        List<Integer> l2 = fresh();
        l2.remove((Integer) 10);
        System.out.println("2 remove((Integer) 10)         -> " + l2 + "   （强转，也常见）");

        List<Integer> l3 = fresh();
        l3.removeIf(x -> x == 10);
        System.out.println("3 removeIf(x -> x == 10)       -> " + l3 + "   （意图最明确，还能删全部匹配）");

        List<Integer> l4 = fresh();
        l4.remove(l4.indexOf(10));
        System.out.println("4 remove(indexOf(10))          -> " + l4 + "   （但 indexOf 返回 -1 时会抛异常，慎用）");

        System.out.println("\n反例：下面这个看着像按值删，其实不是");
        List<Integer> l5 = fresh();
        int value = 10;
        try {
            l5.remove(value);       // value 是 int 变量，依然走 remove(int)
            System.out.println("  int value = 10; list.remove(value) -> " + l5);
        } catch (IndexOutOfBoundsException e) {
            System.out.println("  int value = 10; list.remove(value) -> IndexOutOfBoundsException");
            System.out.println("    （它当成下标 10 了，而 size 只有 3。幸运的是这次报错了）");
        }

        List<Integer> l6 = fresh();
        Integer boxed = 10;
        l6.remove(boxed);           // boxed 是 Integer，走 remove(Object)
        System.out.println("  Integer boxed = 10; list.remove(boxed) -> " + l6 + "   <- 这个是按值删");
        System.out.println("\n所以变量声明成 int 还是 Integer，会改变方法的调用目标。");
    }

    private static List<Integer> fresh() {
        return new ArrayList<>(List.of(10, 20, 30));
    }

    // --------------------------------------------------------- 越界的表现
    private static void indexOutOfBounds() {
        System.out.println("\n=== 3. 两个 remove 对「找不到」的反应不同 ===");
        List<Integer> list = fresh();
        System.out.println("列表：" + list + "（size = 3）");

        try {
            list.remove(10);                       // 按下标，10 越界
        } catch (IndexOutOfBoundsException e) {
            System.out.println("remove(10)                  -> IndexOutOfBoundsException: " + e.getMessage());
        }

        boolean r = list.remove(Integer.valueOf(999));
        System.out.println("remove(Integer.valueOf(999)) -> 返回 " + r + "，不抛异常");

        System.out.println("\n返回值类型也不一样：");
        System.out.println("  remove(int)    返回 E       —— 被删掉的元素");
        System.out.println("  remove(Object) 返回 boolean —— 是否删掉了");
        List<Integer> l2 = fresh();
        Integer removed = l2.remove(0);
        System.out.println("  l2.remove(0) 返回 " + removed + "（元素本身）");
        boolean ok = l2.remove(Integer.valueOf(20));
        System.out.println("  l2.remove(Integer.valueOf(20)) 返回 " + ok + "（布尔）");

        System.out.println("\n注意：如果你写 Integer x = list.remove(0); 编译没问题；");
        System.out.println("但写 boolean b = list.remove(0); 就编译不过 —— 返回类型对不上。");
    }

    // ----------------------------------------------- indexOf / contains 没这问题
    private static void sameForIndexOf() {
        System.out.println("\n=== 4. 好消息：indexOf / contains 没有这个问题 ===");
        List<Integer> list = fresh();
        System.out.println("列表：" + list);
        System.out.println("indexOf(10)   = " + list.indexOf(10) + "（参数是 Object，自动装箱，按值找）");
        System.out.println("contains(10)  = " + list.contains(10) + "（同上）");
        System.out.println("get(0)        = " + list.get(0) + "（只有一个 get(int)，按下标）");
        System.out.println("set(0, 99)    -> " + setAndReturn(list) + "（set(int, E)，第一个参数一定是下标）");
        System.out.println("\n只有 remove 有 (int) 和 (Object) 两个版本，所以只有 remove 会出事。");
    }

    private static List<Integer> setAndReturn(List<Integer> list) {
        list.set(0, 99);
        return list;
    }

    // ------------------------------------------------------- removeAll 的坑
    private static void removeAllTrap() {
        System.out.println("\n=== 5. 关联问题：removeAll 的元素类型要对得上 ===");

        List<Integer> list = new ArrayList<>(List.of(1, 2, 3, 4));
        List<Long> longs = List.of(1L, 2L);
        List<Integer> ints = List.of(1, 2);

        List<Integer> a = new ArrayList<>(list);
        a.removeAll(longs);
        System.out.println("List<Integer>.removeAll(List<Long> [1L, 2L]) -> " + a + "   <- 什么都没删！");

        List<Integer> b = new ArrayList<>(list);
        b.removeAll(ints);
        System.out.println("List<Integer>.removeAll(List<Integer> [1, 2]) -> " + b + "   <- 正确");

        System.out.println("\n原因：removeAll 的签名是 removeAll(Collection<?> c)，泛型是通配符，");
        System.out.println("所以传任何集合都能编译。判断是否相等用的是 equals，而：");
        System.out.println("  Integer.valueOf(1).equals(1L) = " + Integer.valueOf(1).equals(1L));
        System.out.println("  Integer 的 equals 会先判断 instanceof Integer，Long 直接 false");
        System.out.println();
        System.out.println("同样的道理也适用于 contains / containsAll / indexOf / retainAll：");
        System.out.println("  list.contains(1L)  = " + list.contains(1L) + "   <- 悄悄返回 false");
        System.out.println("  list.contains(1)   = " + list.contains(1));
        System.out.println("\n长整型 ID 和 Integer 混用是实际项目里的高发区：");
        System.out.println("  数据库主键是 bigint -> Java 里是 Long");
        System.out.println("  前端传的数字被解析成 Integer");
        System.out.println("  两边一比较，永远 false，而且不报错。");
    }

    // ------------------------------------------------------------ null 处理
    private static void nullHandling() {
        System.out.println("\n=== 6. null 的处理 ===");
        List<String> list = new ArrayList<>(List.of("A", "B"));
        list.add(null);
        list.add("C");
        System.out.println("列表：" + list + "（ArrayList 允许 null）");
        System.out.println("contains(null) = " + list.contains(null));
        System.out.println("indexOf(null)  = " + list.indexOf(null));
        list.remove(null);
        System.out.println("remove(null)   -> " + list + "（能删掉）");

        System.out.println("\n但遍历时就要小心了：");
        List<String> l2 = new ArrayList<>(List.of("a", "b"));
        l2.add(null);
        int upper = 0;
        for (String s : l2) {
            if (s != null && s.startsWith("a")) {    // 必须判空
                upper++;
            }
        }
        System.out.println("  安全写法命中 " + upper + " 个");
        try {
            for (String s : l2) {
                if (s.startsWith("a")) {
                    upper++;
                }
            }
        } catch (NullPointerException e) {
            System.out.println("  不判空 -> NullPointerException");
        }
        System.out.println("  用 Objects.nonNull 过滤更干净："
                + l2.stream().filter(Objects::nonNull).toList());

        System.out.println("\n排序遇到 null 直接炸：");
        try {
            l2.sort(null);
        } catch (NullPointerException e) {
            System.out.println("  l2.sort(null) 按自然顺序排 -> NullPointerException");
        }
        System.out.println("  要排就用 Comparator.nullsFirst："
                + sortNullsFirst(l2));

        System.out.println("\n建议：List 里尽量不要放 null。需要表达「空」就用空字符串、");
        System.out.println("Optional 或者干脆不放这个元素。放了 null，每个消费方都得记得判空。");
    }

    private static List<String> sortNullsFirst(List<String> list) {
        List<String> copy = new ArrayList<>(list);
        copy.sort(java.util.Comparator.nullsFirst(java.util.Comparator.naturalOrder()));
        return copy;
    }

    // ------------------------------------------------------------- 检查清单
    private static void checklist() {
        System.out.println("\n=== 7. 检查清单 ===");
        System.out.println("看到 List<Integer> 或 List<Long> 上的 remove，先问三个问题：");
        System.out.println("  1 我是想按下标删还是按值删？");
        System.out.println("  2 参数的【静态类型】是 int 还是 Integer？");
        System.out.println("  3 如果是按值删，有没有包一层 Integer.valueOf() 或改用 removeIf？");
        System.out.println();
        System.out.println("最省心的习惯：");
        System.out.println("  按值删一律写 removeIf(x -> x == 目标值)，不给重载决议留余地。");
        System.out.println("  按下标删一律写 remove(索引变量)，并且变量名带 index/idx。");
    }
}
