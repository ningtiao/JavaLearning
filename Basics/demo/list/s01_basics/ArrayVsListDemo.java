import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * 数组 vs List：为什么需要 List
 * <p>
 * 对照三件事：扩容、删除、查找。
 * 同样的需求，数组要手写多少代码，List 要多少。
 */
public class ArrayVsListDemo {

    public static void main(String[] args) {
        System.out.println("=== 1. 长度：数组定死，List 自己长 ===");
        lengthCompare();

        System.out.println("\n=== 2. 中间删除：数组要手动搬移元素 ===");
        removeCompare();

        System.out.println("\n=== 3. 查找与打印 ===");
        searchCompare();

        System.out.println("\n=== 4. 数组存基本类型，List 只能存对象 ===");
        primitiveCompare();
    }

    /** 数组长度不可变，想加第 4 个元素必须新建更大的数组再拷贝 */
    private static void lengthCompare() {
        // --- 数组写法 ---
        String[] arr = new String[3];
        arr[0] = "张三";
        arr[1] = "李四";
        arr[2] = "王五";
        // arr[3] = "赵六";  // 运行时 ArrayIndexOutOfBoundsException

        // 想加第 4 个人：新建数组 + 拷贝 + 换引用，三步
        String[] bigger = new String[arr.length + 1];
        System.arraycopy(arr, 0, bigger, 0, arr.length);
        bigger[arr.length] = "赵六";
        arr = bigger;
        System.out.println("数组加一个元素：" + Arrays.toString(arr) + "，写了 3 行");

        // --- List 写法 ---
        List<String> list = new ArrayList<>();
        list.add("张三");
        list.add("李四");
        list.add("王五");
        list.add("赵六");          // 一行，容量不够它自己扩
        System.out.println("List 加一个元素：" + list + "，写了 1 行");

        System.out.println("数组长度用 arr.length = " + arr.length
                + "，List 用 list.size() = " + list.size());
    }

    /** 删掉中间一个元素：数组要把后面的全部往前搬，还要维护"有效长度" */
    private static void removeCompare() {
        // --- 数组写法：删掉下标 1 ---
        String[] arr = {"张三", "李四", "王五", "赵六"};
        int size = arr.length;
        int removeIndex = 1;
        for (int i = removeIndex; i < size - 1; i++) {
            arr[i] = arr[i + 1];       // 后面的往前挪
        }
        arr[size - 1] = null;          // 最后一格置空，否则残留重复数据
        size--;                        // 数组长度不会变，只能自己记"有效长度"
        System.out.println("数组删除后底层  ：" + Arrays.toString(arr));
        System.out.println("数组 arr.length = " + arr.length + "，但有效元素只有 " + size + " 个（长度和实际不一致）");

        // --- List 写法 ---
        List<String> list = new ArrayList<>(List.of("张三", "李四", "王五", "赵六"));
        list.remove(1);
        System.out.println("List 删除后       ：" + list + "，size() = " + list.size() + "（始终一致）");
    }

    private static void searchCompare() {
        String[] arr = {"张三", "李四", "王五"};
        List<String> list = new ArrayList<>(List.of("张三", "李四", "王五"));

        // 数组判断"包含"要自己写循环
        boolean found = false;
        for (String s : arr) {
            if ("李四".equals(s)) {
                found = true;
                break;
            }
        }
        System.out.println("数组包含李四：" + found + "（自己写循环）");
        System.out.println("List 包含李四：" + list.contains("李四") + "（contains 一行）");

        // 打印
        System.out.println("数组直接打印：" + arr.toString().substring(0, 10) + "...（是地址，没法看）");
        System.out.println("数组要用 Arrays.toString：" + Arrays.toString(arr));
        System.out.println("List 直接打印：" + list + "（重写了 toString）");
    }

    private static void primitiveCompare() {
        int[] nums = {1, 2, 3};                       // 数组可以直接存 int
        System.out.println("int[] 每个元素占 4 字节，无包装开销：" + Arrays.toString(nums));

        // List<int> 编译不过，只能 List<Integer>
        List<Integer> list = new ArrayList<>();
        list.add(1);                                  // 自动装箱 int -> Integer
        list.add(2);
        list.add(3);
        int first = list.get(0);                      // 自动拆箱 Integer -> int
        System.out.println("List<Integer> 存的是对象引用，有装箱开销：" + list + "，get(0) 拆箱得到 " + first);
        System.out.println("结论：元素量极大且是基本类型时，数组更省内存；其余场景一律用 List");
    }
}
