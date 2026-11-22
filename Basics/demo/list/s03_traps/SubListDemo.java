import java.util.ArrayList;
import java.util.List;

/**
 * subList 是视图，不是拷贝。
 * <p>
 * 这是 List 里最隐蔽的一个坑：代码看起来是"取一段出来"，
 * 实际上拿到的是一个指向原列表的窗口，双向联动。
 */
public class SubListDemo {

    public static void main(String[] args) {
        basics();
        viewWritesThrough();
        parentModificationBreaksView();
        clearIdiom();
        memoryLeak();
        correctWay();
        paging();
    }

    // -------------------------------------------------------------- 1. 基础
    private static void basics() {
        System.out.println("=== 1. subList(from, to) 基础 ===");
        List<String> list = new ArrayList<>(List.of("A", "B", "C", "D", "E"));
        System.out.println("列表          : " + list);
        System.out.println("subList(1, 4)  : " + list.subList(1, 4) + "   <- 左闭右开，含下标 1,2,3");
        System.out.println("subList(0, 0)  : " + list.subList(0, 0) + "   <- 空列表，合法");
        System.out.println("subList(5, 5)  : " + list.subList(5, 5) + "   <- from == size 也合法");

        try {
            list.subList(3, 1);
        } catch (Exception e) {
            System.out.println("subList(3, 1)  : " + e.getClass().getSimpleName()
                    + " -> " + e.getMessage() + "（from 不能大于 to）");
        }
        try {
            list.subList(0, 99);
        } catch (Exception e) {
            System.out.println("subList(0, 99) : " + e.getClass().getSimpleName() + "（to 超过 size）");
        }
    }

    // ------------------------------------------------------ 2. 改视图影响原列表
    private static void viewWritesThrough() {
        System.out.println("\n=== 2. 改子列表，原列表跟着变 ===");
        List<String> parent = new ArrayList<>(List.of("A", "B", "C", "D", "E"));
        List<String> sub = parent.subList(1, 4);
        System.out.println("原列表 : " + parent);
        System.out.println("子列表 : " + sub);

        sub.set(0, "改了");
        System.out.println("\nsub.set(0, \"改了\")：");
        System.out.println("  子列表 -> " + sub);
        System.out.println("  原列表 -> " + parent + "   <- 下标 1 被改了");

        sub.add("新增");
        System.out.println("\nsub.add(\"新增\")：");
        System.out.println("  子列表 -> " + sub);
        System.out.println("  原列表 -> " + parent + "   <- 插到了原列表下标 4 的位置");

        sub.remove(0);
        System.out.println("\nsub.remove(0)：");
        System.out.println("  子列表 -> " + sub);
        System.out.println("  原列表 -> " + parent + "   <- 原列表也少了一个");

        System.out.println("\nsubList 返回的是 ArrayList 的内部类 SubList，类型：" + sub.getClass().getSimpleName());
        System.out.println("它不存数据，只存 [原列表引用, offset, size]，所有读写都转发给原列表。");
    }

    // ------------------------------------------------ 3. 改原列表让视图失效
    private static void parentModificationBreaksView() {
        System.out.println("\n=== 3. 改原列表（结构性修改），子列表立刻失效 ===");
        List<String> parent = new ArrayList<>(List.of("A", "B", "C", "D", "E"));
        List<String> sub = parent.subList(1, 4);
        System.out.println("原列表 " + parent + "，子列表 " + sub);

        parent.add("F");                 // 结构性修改
        System.out.println("\n执行 parent.add(\"F\") 之后，再访问子列表：");
        try {
            System.out.println(sub);
        } catch (Exception e) {
            System.out.println("  打印 sub       -> " + e.getClass().getSimpleName());
        }
        try {
            sub.get(0);
        } catch (Exception e) {
            System.out.println("  sub.get(0)     -> " + e.getClass().getSimpleName());
        }
        try {
            sub.size();
            System.out.println("  sub.size()     -> " + sub.size() + "（size 不检查，所以不抛）");
        } catch (Exception e) {
            System.out.println("  sub.size()     -> " + e.getClass().getSimpleName());
        }

        System.out.println("\n原因同样是 modCount 校验：子列表记着创建时原列表的 modCount，");
        System.out.println("原列表一增删，两边对不上，子列表的大部分方法就抛 CME。");

        System.out.println("\n但 set 不算结构性修改，不会让子列表失效：");
        List<String> p2 = new ArrayList<>(List.of("A", "B", "C", "D"));
        List<String> s2 = p2.subList(1, 3);
        p2.set(0, "改值");
        System.out.println("  parent.set(0, ...) 之后 sub = " + s2 + "（正常）");
    }

    // ------------------------------------------------------ 4. 批量删除技巧
    private static void clearIdiom() {
        System.out.println("\n=== 4. 视图特性的正当用法：批量删除一段 ===");
        List<Integer> list = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            list.add(i);
        }
        System.out.println("原列表            : " + list);

        list.subList(2, 5).clear();      // 一行删掉下标 2,3,4
        System.out.println("subList(2,5).clear(): " + list + "   <- 一行删掉一整段");

        System.out.println("\n等价的手写版本（要注意倒序，不然下标会乱）：");
        List<Integer> l2 = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            l2.add(i);
        }
        for (int i = 4; i >= 2; i--) {
            l2.remove(i);
        }
        System.out.println("  倒序 remove 结果  : " + l2);

        System.out.println("\n只保留前 N 个元素：");
        List<Integer> l3 = new ArrayList<>(List.of(1, 2, 3, 4, 5, 6, 7, 8));
        int keep = 3;
        if (l3.size() > keep) {
            l3.subList(keep, l3.size()).clear();
        }
        System.out.println("  保留前 3 个 -> " + l3);
    }

    // ---------------------------------------------------------- 5. 内存泄漏
    private static void memoryLeak() {
        System.out.println("\n=== 5. 视图会导致内存泄漏 ===");
        System.out.println("子列表持有原列表的引用，所以原列表无法被 GC 回收。");
        System.out.println();
        System.out.println("典型事故代码：");
        System.out.println("    List<String> loadAndTakeFirst3() {");
        System.out.println("        List<String> huge = loadMillionRows();   // 100 万行");
        System.out.println("        return huge.subList(0, 3);               // 只要 3 条");
        System.out.println("    }");
        System.out.println();
        System.out.println("调用方以为自己只持有 3 个元素，实际上整个 100 万行的数组都被钉在堆里。");

        List<byte[]> huge = new ArrayList<>();
        for (int i = 0; i < 200; i++) {
            huge.add(new byte[100 * 1024]);          // 约 20 MB
        }
        List<byte[]> leaked = huge.subList(0, 2);
        System.out.println("\n实测：构造约 20 MB 的列表，取 subList(0, 2)");
        System.out.println("  子列表 size = " + leaked.size()
                + "，但它的 getClass() = " + leaked.getClass().getName());
        System.out.println("  只要 leaked 还活着，那 20 MB 一个字节都回收不了。");

        List<byte[]> safe = new ArrayList<>(huge.subList(0, 2));
        huge = null;                                  // 现在 20 MB 可以回收了
        System.out.println("\n  改成 new ArrayList<>(huge.subList(0, 2))：size = " + safe.size()
                + "，和原列表再无关系");
        System.out.println("  （huge 置 null 后即可被回收）");
    }

    // -------------------------------------------------------- 6. 正确做法
    private static void correctWay() {
        System.out.println("\n=== 6. 要独立的一段，就显式拷贝 ===");
        List<String> parent = new ArrayList<>(List.of("A", "B", "C", "D", "E"));

        List<String> copy1 = new ArrayList<>(parent.subList(1, 4));
        List<String> copy2 = List.copyOf(parent.subList(1, 4));
        List<String> copy3 = parent.stream().skip(1).limit(3).toList();

        parent.set(1, "原列表改了");
        parent.add("原列表加了");

        System.out.println("原列表改动后：" + parent);
        System.out.println("  new ArrayList<>(subList(1,4)) -> " + copy1 + "（独立，可变）");
        System.out.println("  List.copyOf(subList(1,4))     -> " + copy2 + "（独立，不可变）");
        System.out.println("  stream().skip(1).limit(3)     -> " + copy3 + "（独立，不可变）");

        System.out.println("\n判断口诀：");
        System.out.println("  只在当前方法里读一下     -> 直接用 subList，省一次拷贝");
        System.out.println("  要往外返回 / 要长期持有  -> 必须 new ArrayList<>() 或 List.copyOf() 包一层");
    }

    // ------------------------------------------------------------ 7. 分页
    private static void paging() {
        System.out.println("\n=== 7. 实用场景：内存分页 ===");
        List<String> all = new ArrayList<>();
        for (int i = 1; i <= 23; i++) {
            all.add("数据" + i);
        }
        int pageSize = 10;
        int totalPages = (all.size() + pageSize - 1) / pageSize;   // 向上取整
        System.out.println("共 " + all.size() + " 条，每页 " + pageSize + " 条，共 " + totalPages + " 页");

        for (int page = 1; page <= totalPages + 1; page++) {
            System.out.println("  第 " + page + " 页: " + page(all, page, pageSize));
        }

        System.out.println("\n关键是 toIndex 要用 Math.min 夹一下，否则最后一页会 IndexOutOfBounds：");
        System.out.println("    int to = Math.min(from + pageSize, list.size());");
    }

    private static <T> List<T> page(List<T> list, int pageNo, int pageSize) {
        int from = (pageNo - 1) * pageSize;
        if (from >= list.size()) {
            return List.of();                                       // 超出范围返回空，不抛异常
        }
        int to = Math.min(from + pageSize, list.size());
        return new ArrayList<>(list.subList(from, to));              // 拷贝，不返回视图
    }
}
