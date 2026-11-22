import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * Arrays.asList 的四个坑。
 * <p>
 * 这个方法太常用，坑也太常踩。核心认知：
 * 它返回的不是 java.util.ArrayList，而是 Arrays 的内部类 Arrays$ArrayList，
 * 一个"套在数组外面的壳"。
 */
public class ArraysAsListDemo {

    public static void main(String[] args) {
        trap1NotRealArrayList();
        trap2FixedSize();
        trap3WriteThrough();
        trap4PrimitiveArray();
        correctUsage();
        whenItIsFine();
    }

    // ------------------------------------------------- 坑 1：类型不是 ArrayList
    private static void trap1NotRealArrayList() {
        System.out.println("=== 坑 1：返回值不是 java.util.ArrayList ===");
        List<String> list = Arrays.asList("A", "B", "C");
        System.out.println("实际类型：" + list.getClass().getName());
        System.out.println("它是 Arrays 的一个私有静态内部类，只是名字也叫 ArrayList。");
        System.out.println();
        System.out.println("所以下面这行能通过编译，但运行时必炸：");
        System.out.println("    ArrayList<String> l = (ArrayList<String>) Arrays.asList(\"A\");");
        try {
            @SuppressWarnings("unused")
            ArrayList<String> bad = (ArrayList<String>) (List<String>) Arrays.asList("A");
        } catch (ClassCastException e) {
            System.out.println("实测强转：ClassCastException");
            System.out.println("  " + e.getMessage());
        }
    }

    // ----------------------------------------------------- 坑 2：长度固定
    private static void trap2FixedSize() {
        System.out.println("\n=== 坑 2：长度固定，不能 add / remove ===");
        List<String> list = Arrays.asList("A", "B", "C");
        System.out.println("列表：" + list);

        try {
            list.add("D");
        } catch (UnsupportedOperationException e) {
            System.out.println("add(\"D\")    -> UnsupportedOperationException");
        }
        try {
            list.remove(0);
        } catch (UnsupportedOperationException e) {
            System.out.println("remove(0)   -> UnsupportedOperationException");
        }
        try {
            list.clear();
        } catch (UnsupportedOperationException e) {
            System.out.println("clear()     -> UnsupportedOperationException");
        }
        list.set(0, "改过了");
        System.out.println("set(0, ...)  -> 成功：" + list + "   <- 注意 set 是允许的！");

        System.out.println("\n原因：它继承 AbstractList，只实现了 get/set/size，");
        System.out.println("没实现 add/remove，父类的默认实现就是抛 UnsupportedOperationException。");
        System.out.println("因为底层是一个定长数组，长度根本改不了。");
        System.out.println();
        System.out.println("这和 List.of() 的区别：");
        System.out.println("  Arrays.asList  -> 定长但可改值（set 可以）");
        System.out.println("  List.of        -> 完全不可变（set 也不行）");
        try {
            List.of("A").set(0, "X");
        } catch (UnsupportedOperationException e) {
            System.out.println("  实测 List.of(\"A\").set(0, \"X\") -> UnsupportedOperationException");
        }
    }

    // ------------------------------------------------ 坑 3：和原数组联动
    private static void trap3WriteThrough() {
        System.out.println("\n=== 坑 3：它和原数组是同一份数据，互相影响 ===");
        String[] arr = {"A", "B", "C"};
        List<String> list = Arrays.asList(arr);

        System.out.println("数组：" + Arrays.toString(arr) + "，列表：" + list);

        list.set(0, "改列表");
        System.out.println("\n改列表 list.set(0, \"改列表\")：");
        System.out.println("  列表 -> " + list);
        System.out.println("  数组 -> " + Arrays.toString(arr) + "   <- 数组也变了");

        arr[2] = "改数组";
        System.out.println("\n改数组 arr[2] = \"改数组\"：");
        System.out.println("  数组 -> " + Arrays.toString(arr));
        System.out.println("  列表 -> " + list + "   <- 列表也变了");

        System.out.println("\nArrays.asList 没有拷贝数据，只是把数组引用存了起来。");
        System.out.println("把这种列表传给别的方法，对方改了值，你的数组会跟着变 —— 很难查的 bug。");

        // 对比：真拷贝
        String[] arr2 = {"X", "Y"};
        List<String> copy = new ArrayList<>(Arrays.asList(arr2));
        copy.set(0, "只改列表");
        System.out.println("\n用 new ArrayList<>(Arrays.asList(arr2)) 包一层：");
        System.out.println("  列表 -> " + copy + "，数组 -> " + Arrays.toString(arr2) + "   <- 数组没变，是真拷贝");
    }

    // --------------------------------------------- 坑 4：基本类型数组
    private static void trap4PrimitiveArray() {
        System.out.println("\n=== 坑 4：传 int[] 进去，得到 size=1 的列表 ===");
        int[] nums = {1, 2, 3};
        List<int[]> wrong = Arrays.asList(nums);
        System.out.println("int[] nums = {1, 2, 3};");
        System.out.println("Arrays.asList(nums).size() = " + wrong.size() + "   <- 期望 3，实际 1");
        System.out.println("元素类型：" + wrong.get(0).getClass().getSimpleName()
                + "，内容 " + Arrays.toString(wrong.get(0)));
        System.out.println();
        System.out.println("原因：asList 的签名是 asList(T... a)，T 必须是引用类型。");
        System.out.println("int[] 本身是一个对象，所以被当成「一个元素」塞进去了。");

        Integer[] boxed = {1, 2, 3};
        List<Integer> right = Arrays.asList(boxed);
        System.out.println("\n换成 Integer[]：size = " + right.size() + "，内容 " + right + "   <- 正确");

        System.out.println("\nint[] 转 List<Integer> 的两种正确写法：");
        List<Integer> way1 = Arrays.stream(nums).boxed().collect(Collectors.toList());
        System.out.println("  Arrays.stream(nums).boxed().collect(toList()) -> " + way1 + "（可变）");
        List<Integer> way2 = IntStream.of(nums).boxed().toList();
        System.out.println("  IntStream.of(nums).boxed().toList()           -> " + way2 + "（不可变，JDK 16+）");
    }

    // ------------------------------------------------------- 正确用法
    private static void correctUsage() {
        System.out.println("\n=== 想要一个可变 List 的三种写法 ===");

        String[] arr = {"A", "B", "C"};

        List<String> w1 = new ArrayList<>(Arrays.asList(arr));
        w1.add("D");
        System.out.println("1 new ArrayList<>(Arrays.asList(arr))     -> " + w1);

        List<String> w2 = new ArrayList<>(List.of("A", "B", "C"));
        w2.add("D");
        System.out.println("2 new ArrayList<>(List.of(...))          -> " + w2 + "（JDK 9+，更常用）");

        List<String> w3 = Arrays.stream(arr).collect(Collectors.toCollection(ArrayList::new));
        w3.add("D");
        System.out.println("3 Stream + toCollection(ArrayList::new)  -> " + w3);

        System.out.println("\n注意 Collectors.toList() 不保证返回类型：");
        List<String> w4 = Arrays.stream(arr).collect(Collectors.toList());
        System.out.println("  collect(Collectors.toList()) 当前实现返回 "
                + w4.getClass().getSimpleName() + "，可变，但文档没承诺");
        List<String> w5 = Arrays.stream(arr).toList();
        System.out.println("  stream().toList()（JDK 16+）返回 "
                + w5.getClass().getSimpleName() + "，明确不可变");
        try {
            w5.add("X");
        } catch (UnsupportedOperationException e) {
            System.out.println("  w5.add(\"X\") -> UnsupportedOperationException");
        }
    }

    // --------------------------------------------------- 什么时候可以用
    private static void whenItIsFine() {
        System.out.println("\n=== Arrays.asList 什么时候可以放心用 ===");
        System.out.println("只读、临时、不往外传 —— 这三个条件都满足时，它最省事。");

        // 场景 1：当作只读的参数
        System.out.println("\n1 当方法参数（只读）：");
        List<String> allowed = Arrays.asList("admin", "root", "ops");
        System.out.println("  allowed.contains(\"root\") = " + allowed.contains("root"));

        // 场景 2：批量 addAll
        System.out.println("\n2 配合 addAll 批量添加：");
        List<String> target = new ArrayList<>();
        target.addAll(Arrays.asList("A", "B", "C"));
        System.out.println("  target = " + target);

        // 场景 3：快速遍历数组
        System.out.println("\n3 快速把数组变成可遍历的东西（但增强 for 本来就能遍历数组）");

        System.out.println("\n不过在 JDK 9 之后，这些场景用 List.of 更好：");
        System.out.println("  语义更明确（真不可变）、不和数组联动、null 会直接报错而不是悄悄存进去");
        List<String> withNull = Arrays.asList("A", null);
        System.out.println("  Arrays.asList(\"A\", null) -> " + withNull + "（允许 null）");
        try {
            List.of("A", null);
        } catch (NullPointerException e) {
            System.out.println("  List.of(\"A\", null)       -> NullPointerException（不允许 null）");
        }
    }
}
