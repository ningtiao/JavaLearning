import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * List 和数组的互相转换，以及 toArray() 的类型坑。
 */
public class ToArrayDemo {

    public static void main(String[] args) {
        toArrayNoArg();
        toArrayWithType();
        primitiveConversion();
        arrayToList();
        twoDimensional();
        summary();
    }

    // -------------------------------------------- 1. toArray() 返回 Object[]
    private static void toArrayNoArg() {
        System.out.println("=== 1. toArray() 返回的是 Object[]，不是 String[] ===");
        List<String> list = new ArrayList<>(List.of("A", "B", "C"));

        Object[] objects = list.toArray();
        System.out.println("list.toArray() 的运行时类型：" + objects.getClass().getSimpleName());
        System.out.println("内容：" + Arrays.toString(objects));

        System.out.println("\n所以这行代码会炸：");
        System.out.println("    String[] arr = (String[]) list.toArray();");
        try {
            @SuppressWarnings("unused")
            String[] bad = (String[]) (Object) list.toArray();
            System.out.println("    居然没炸");
        } catch (ClassCastException e) {
            System.out.println("    ClassCastException: " + e.getMessage());
        }
        System.out.println("\n原因：ArrayList 内部就是 Object[]，无参 toArray 直接 Arrays.copyOf 一份，");
        System.out.println("运行时类型仍是 Object[]。而 Object[] 不是 String[] 的子类型，强转必失败。");
        System.out.println("泛型的类型参数在运行时已被擦除，JVM 不知道这个 List 装的是 String。");
    }

    // --------------------------------------- 2. toArray(T[]) 才有正确类型
    private static void toArrayWithType() {
        System.out.println("\n=== 2. 正确写法：toArray(T[]) 或 toArray(IntFunction) ===");
        List<String> list = new ArrayList<>(List.of("A", "B", "C"));

        String[] a1 = list.toArray(new String[0]);
        System.out.println("toArray(new String[0])   -> 类型 " + a1.getClass().getSimpleName()
                + "，内容 " + Arrays.toString(a1));

        String[] a2 = list.toArray(String[]::new);
        System.out.println("toArray(String[]::new)   -> 类型 " + a2.getClass().getSimpleName()
                + "，内容 " + Arrays.toString(a2) + "（JDK 11+，最推荐）");

        String[] a3 = list.stream().toArray(String[]::new);
        System.out.println("stream().toArray(...)    -> 类型 " + a3.getClass().getSimpleName()
                + "，内容 " + Arrays.toString(a3));

        System.out.println("\n传入数组的长度怎么选？");
        String[] small = list.toArray(new String[0]);
        System.out.println("  new String[0]  : 长度不够，方法内部新建一个刚好大小的 -> 长度 " + small.length);

        String[] exact = list.toArray(new String[list.size()]);
        System.out.println("  new String[3]  : 长度刚好，直接填进去 -> 长度 " + exact.length);

        String[] big = list.toArray(new String[5]);
        System.out.println("  new String[5]  : 长度超了，多余位置填 null -> "
                + Arrays.toString(big) + "，长度 " + big.length);
        System.out.println("    这个要小心：后面有 null，遍历时容易 NPE");

        System.out.println("\n为什么一般都写 new String[0]？");
        System.out.println("  它最简洁，而且现代 JVM 下不比 new String[size()] 慢 ——");
        System.out.println("  JIT 能识别这个模式，零长度数组的创建会被优化掉。");
        System.out.println("  （用 new String[size()] 反而有个风险：如果中间列表被并发缩短，");
        System.out.println("   数组尾部会残留 null）");
    }

    // ------------------------------------------ 3. 基本类型数组的转换
    private static void primitiveConversion() {
        System.out.println("\n=== 3. 基本类型数组：toArray 帮不了你 ===");
        List<Integer> list = new ArrayList<>(List.of(1, 2, 3));

        System.out.println("List<Integer> -> int[]：没有现成方法，必须走 Stream");
        int[] ints = list.stream().mapToInt(Integer::intValue).toArray();
        System.out.println("  list.stream().mapToInt(Integer::intValue).toArray() -> " + Arrays.toString(ints));
        int[] ints2 = list.stream().mapToInt(i -> i).toArray();
        System.out.println("  list.stream().mapToInt(i -> i).toArray()            -> " + Arrays.toString(ints2));

        System.out.println("\nint[] -> List<Integer>：也要走 Stream");
        int[] arr = {4, 5, 6};
        List<Integer> l1 = Arrays.stream(arr).boxed().collect(Collectors.toList());
        System.out.println("  Arrays.stream(arr).boxed().collect(toList())  -> " + l1 + "（可变）");
        List<Integer> l2 = Arrays.stream(arr).boxed().toList();
        System.out.println("  Arrays.stream(arr).boxed().toList()           -> " + l2 + "（不可变）");
        List<Integer> l3 = IntStream.of(arr).boxed().collect(Collectors.toList());
        System.out.println("  IntStream.of(arr).boxed().collect(toList())   -> " + l3);

        System.out.println("\n注意 mapToInt 遇到 null 会 NPE：");
        List<Integer> withNull = new ArrayList<>(List.of(1, 2));
        withNull.add(null);
        try {
            withNull.stream().mapToInt(Integer::intValue).toArray();
        } catch (NullPointerException e) {
            System.out.println("  List<Integer> 含 null 时 mapToInt -> NullPointerException");
            System.out.println("  先过滤：" + Arrays.toString(
                    withNull.stream().filter(java.util.Objects::nonNull).mapToInt(i -> i).toArray()));
        }
    }

    // ------------------------------------------------ 4. 数组转 List 的四种
    private static void arrayToList() {
        System.out.println("\n=== 4. 数组 -> List 的四种写法对比 ===");
        String[] arr = {"A", "B", "C"};

        List<String> l1 = Arrays.asList(arr);
        List<String> l2 = List.of(arr);
        List<String> l3 = new ArrayList<>(Arrays.asList(arr));
        List<String> l4 = Arrays.stream(arr).collect(Collectors.toCollection(ArrayList::new));

        System.out.printf("%-42s %-10s %-8s %s%n", "写法", "可变?", "联动?", "类型");
        System.out.printf("%-42s %-10s %-8s %s%n", "Arrays.asList(arr)", "只能 set", "联动",
                l1.getClass().getName().replace("java.util.", ""));   // 注意不是 java.util.ArrayList
        System.out.printf("%-42s %-10s %-8s %s%n", "List.of(arr)", "不可变", "不联动", l2.getClass().getSimpleName());
        System.out.printf("%-42s %-10s %-8s %s%n", "new ArrayList<>(Arrays.asList(arr))", "完全可变", "不联动", l3.getClass().getSimpleName());
        System.out.printf("%-42s %-10s %-8s %s%n", "Arrays.stream(arr).collect(toCollection)", "完全可变", "不联动", l4.getClass().getSimpleName());

        // 验证"联动"
        arr[0] = "改了数组";
        System.out.println("\n把 arr[0] 改成 \"改了数组\" 之后：");
        System.out.println("  Arrays.asList 的结果   -> " + l1 + "   <- 跟着变了");
        System.out.println("  List.of 的结果         -> " + l2 + "   <- 没变");
        System.out.println("  new ArrayList 的结果   -> " + l3 + "   <- 没变");

        System.out.println("\n注意 List.of(arr) 这个写法本身也有歧义风险：");
        Integer[] boxed = {1, 2, 3};
        List<Integer> good = List.of(boxed);
        System.out.println("  List.of(Integer[]{1,2,3}) -> " + good + "，size = " + good.size());
        int[] prim = {1, 2, 3};
        List<int[]> bad = List.of(prim);
        System.out.println("  List.of(int[]{1,2,3})     -> size = " + bad.size()
                + "，元素是整个数组对象（和 Arrays.asList 同一个坑）");
    }

    // --------------------------------------------------- 5. 二维与嵌套
    private static void twoDimensional() {
        System.out.println("\n=== 5. 二维数组 / 嵌套 List ===");
        int[][] matrix = {{1, 2}, {3, 4}, {5, 6}};

        System.out.println("int[][] -> List<List<Integer>>：");
        List<List<Integer>> nested = Arrays.stream(matrix)
                .map(row -> Arrays.stream(row).boxed().toList())
                .toList();
        System.out.println("  " + nested);

        System.out.println("\nList<List<Integer>> -> 扁平化成 List<Integer>：");
        List<Integer> flat = nested.stream().flatMap(List::stream).toList();
        System.out.println("  " + flat);

        System.out.println("\n打印二维数组要用 deepToString，toString 和 toArray 都不行：");
        System.out.println("  Arrays.toString(matrix)     -> " + Arrays.toString(matrix).substring(0, 20) + "...");
        System.out.println("  Arrays.deepToString(matrix) -> " + Arrays.deepToString(matrix));

        System.out.println("\n嵌套 List 的拷贝也要注意深浅：");
        List<List<String>> origin = new ArrayList<>();
        origin.add(new ArrayList<>(List.of("a")));
        List<List<String>> shallow = new ArrayList<>(origin);        // 浅拷贝
        origin.get(0).add("后加的");
        System.out.println("  浅拷贝后改内层：origin = " + origin + "，copy = " + shallow + "   <- copy 也变了");

        List<List<String>> origin2 = new ArrayList<>();
        origin2.add(new ArrayList<>(List.of("a")));
        List<List<String>> deep = origin2.stream()
                .map(ArrayList::new)
                .collect(Collectors.toCollection(ArrayList::new));   // 深一层
        origin2.get(0).add("后加的");
        System.out.println("  逐层拷贝后：   origin = " + origin2 + "，copy = " + deep + "   <- copy 没变");
    }

    // ------------------------------------------------------------- 速查
    private static void summary() {
        System.out.println("\n=== 速查 ===");
        System.out.println("List<T>       -> T[]            : list.toArray(T[]::new)");
        System.out.println("List<Integer> -> int[]          : list.stream().mapToInt(i -> i).toArray()");
        System.out.println("T[]           -> List<T> 可变   : new ArrayList<>(Arrays.asList(arr))");
        System.out.println("T[]           -> List<T> 不可变 : List.of(arr)");
        System.out.println("int[]         -> List<Integer>  : Arrays.stream(arr).boxed().toList()");
        System.out.println();
        System.out.println("两条红线：");
        System.out.println("  1 不要写 (T[]) list.toArray()，一定 ClassCastException");
        System.out.println("  2 不要把基本类型数组传给 asList / List.of，会得到 size=1 的列表");
    }
}
