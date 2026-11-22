import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * List 的泛型：为什么 List&lt;Object&gt; 不能接收 List&lt;String&gt;，
 * 以及 ? extends / ? super 到底该用哪个。
 */
public class GenericListDemo {

    public static void main(String[] args) {
        whyGenerics();
        invariance();
        arrayCovarianceIsBroken();
        extendsIsReadOnly();
        superIsWriteOnly();
        pecs();
        wildcardUnbounded();
        typeErasure();
    }

    // -------------------------------------------------------- 1. 泛型解决什么
    private static void whyGenerics() {
        System.out.println("=== 1. 没有泛型的年代（JDK 1.4 之前）===");
        // 故意用裸类型模拟老代码
        @SuppressWarnings({"rawtypes", "unchecked"})
        List raw = new ArrayList();
        raw.add("字符串");
        raw.add(123);                    // 什么都能放，编译器不管
        raw.add(new Object());
        System.out.println("裸类型 List 内容：" + raw);
        try {
            @SuppressWarnings("unused")
            String s = (String) raw.get(1);   // 取出来必须强转，类型错了就炸
        } catch (ClassCastException e) {
            System.out.println("取 raw.get(1) 强转成 String -> ClassCastException");
        }
        System.out.println("问题：错误在【运行时】才暴露，而且每次取值都要强转。");

        List<String> typed = new ArrayList<>();
        typed.add("字符串");
        // typed.add(123);               // 编译期就报错，根本提交不上去
        String s = typed.get(0);         // 不用强转
        System.out.println("\n有泛型后：" + typed + "，get(0) 直接得到 String \"" + s + "\"");
        System.out.println("泛型的两个收益：");
        System.out.println("  1 类型错误从运行时提前到编译期");
        System.out.println("  2 取值不用强转，代码干净");
        System.out.println();
        System.out.println("顺带：泛型参数必须是引用类型，所以没有 List<int>，只能 List<Integer>。");
        System.out.println("  List<int> list;   // 编译错误：unexpected type");
    }

    // ------------------------------------------------------- 2. 泛型是不变的
    private static void invariance() {
        System.out.println("\n=== 2. List<String> 不是 List<Object> 的子类型 ===");
        System.out.println("虽然 String 是 Object 的子类，但：");
        System.out.println("  List<Object> l = new ArrayList<String>();   // 编译错误");
        System.out.println();
        System.out.println("为什么要这么设计？假设允许，就会发生：");
        System.out.println("    List<String> strings = new ArrayList<>();");
        System.out.println("    List<Object> objects = strings;      // 假设这行合法");
        System.out.println("    objects.add(123);                    // 往里塞了个 Integer");
        System.out.println("    String s = strings.get(0);           // 取出来是 Integer，崩");
        System.out.println();
        System.out.println("所以 Java 规定泛型是【不变的】（invariant）：");
        System.out.println("  List<String> 和 List<Object> 之间没有任何继承关系。");
        System.out.println();
        System.out.println("这就带来一个实际问题：怎么写一个能打印任意 List 的方法？");
        System.out.println("  void print(List<Object> list)   —— 只能传 List<Object>，没用");
        System.out.println("  void print(List<?> list)        —— 可以传任何 List，这才对");
        printAny(List.of("A", "B"));
        printAny(List.of(1, 2, 3));
        printAny(List.of(1.5, 2.5));
    }

    private static void printAny(List<?> list) {
        System.out.println("    printAny 收到 " + list.size() + " 个元素：" + list);
    }

    // ---------------------------------------------------- 3. 数组的协变是个洞
    private static void arrayCovarianceIsBroken() {
        System.out.println("\n=== 3. 对比：数组是协变的，而这是个设计缺陷 ===");
        System.out.println("String[] 可以赋值给 Object[]，编译器放行：");
        String[] strings = {"A", "B"};
        Object[] objects = strings;              // 合法，数组协变
        System.out.println("  Object[] objects = strings;   // 编译通过");
        try {
            objects[0] = 123;                    // 运行时才发现类型不对
        } catch (ArrayStoreException e) {
            System.out.println("  objects[0] = 123;             -> ArrayStoreException");
            System.out.println("    JVM 在每次数组写入时都要做一次类型检查，有运行时开销");
        }
        System.out.println("\n泛型选择了另一条路：编译期就不让你写出这种代码，");
        System.out.println("代价是需要通配符 ? 来恢复灵活性。");
        System.out.println("这也是「不要混用数组和泛型」的根本原因，比如 List<String>[] 是非法的。");
    }

    // ------------------------------------------------ 4. ? extends 只能读
    private static void extendsIsReadOnly() {
        System.out.println("\n=== 4. ? extends T：能读，不能写（生产者）===");
        List<Integer> ints = List.of(1, 2, 3);
        List<Double> doubles = List.of(1.5, 2.5);

        System.out.println("sumAll(List<? extends Number>) 能同时接收两种列表：");
        System.out.println("  sumAll(List<Integer>) = " + sumAll(ints));
        System.out.println("  sumAll(List<Double>)  = " + sumAll(doubles));
        System.out.println();
        System.out.println("但在方法里不能 add：");
        System.out.println("    void f(List<? extends Number> list) {");
        System.out.println("        Number n = list.get(0);   // 可以：取出来一定是 Number");
        System.out.println("        list.add(1);              // 编译错误！");
        System.out.println("    }");
        System.out.println();
        System.out.println("为什么不能 add：编译器只知道「元素是 Number 的某个子类」，");
        System.out.println("但不知道具体是哪个。实参可能是 List<Double>，往里塞 Integer 就错了。");
        System.out.println("唯一能 add 的值是 null —— 因为 null 属于任何类型。");
    }

    private static double sumAll(List<? extends Number> list) {
        double sum = 0;
        for (Number n : list) {        // 读：安全
            sum += n.doubleValue();
        }
        // list.add(1);                // 写：编译错误
        return sum;
    }

    // ------------------------------------------------ 5. ? super 只能写
    private static void superIsWriteOnly() {
        System.out.println("\n=== 5. ? super T：能写，读出来只是 Object（消费者）===");
        List<Number> numbers = new ArrayList<>();
        List<Object> objects = new ArrayList<>();

        addIntegers(numbers);
        addIntegers(objects);
        System.out.println("addIntegers(List<? super Integer>) 能同时接收两种列表：");
        System.out.println("  List<Number> -> " + numbers);
        System.out.println("  List<Object> -> " + objects);
        System.out.println();
        System.out.println("写是安全的：不管实参是 List<Number> 还是 List<Object>，");
        System.out.println("Integer 都能放进去（因为它们都是 Integer 的父类型）。");
        System.out.println();
        System.out.println("但读出来只能当 Object：");
        System.out.println("    void f(List<? super Integer> list) {");
        System.out.println("        Integer i = list.get(0);   // 编译错误");
        System.out.println("        Object  o = list.get(0);   // 只能这样");
        System.out.println("    }");
        System.out.println("因为实参可能是 List<Object>，里面装的不一定是 Integer。");
    }

    private static void addIntegers(List<? super Integer> list) {
        list.add(1);                   // 写：安全
        list.add(2);
        // Integer i = list.get(0);    // 读：编译错误
        Object o = list.get(0);        // 只能读成 Object
        if (o == null) {
            throw new IllegalStateException();
        }
    }

    // -------------------------------------------------------- 6. PECS 口诀
    private static void pecs() {
        System.out.println("\n=== 6. 记忆口诀：PECS ===");
        System.out.println("  Producer Extends, Consumer Super");
        System.out.println("  这个集合是【给我提供数据】的 -> ? extends");
        System.out.println("  这个集合是【接收我写入】的 -> ? super");
        System.out.println();
        System.out.println("JDK 自己就是这么用的，看 List 的两个方法签名：");
        System.out.println("  boolean addAll(Collection<? extends E> c)");
        System.out.println("    c 是数据来源（生产者），所以 extends");
        System.out.println("  static <T> void copy(List<? super T> dest, List<? extends T> src)");
        System.out.println("    dest 接收数据（消费者）用 super，src 提供数据（生产者）用 extends");

        System.out.println("\n实际效果：addAll 因为用了 extends，才能这样写 ——");
        List<Number> target = new ArrayList<>();
        target.addAll(List.of(1, 2));              // List<Integer>
        target.addAll(List.of(1.5, 2.5));          // List<Double>
        System.out.println("  List<Number>.addAll(List<Integer>) 和 addAll(List<Double>) 都合法");
        System.out.println("  结果：" + target);
        System.out.println("  如果签名写成 addAll(Collection<E> c)，上面两行都会编译失败。");

        System.out.println("\n自己写泛型方法时的实测：");
        List<Object> dest = new ArrayList<>(Arrays.asList(null, null, null));
        copyAll(dest, List.of(1, 2, 3));
        System.out.println("  copyAll(List<Object>, List<Integer>) -> " + dest);
        List<Number> dest2 = new ArrayList<>(Arrays.asList(null, null));
        copyAll(dest2, List.of(1.5, 2.5));
        System.out.println("  copyAll(List<Number>, List<Double>)  -> " + dest2);
    }

    private static <T> void copyAll(List<? super T> dest, List<? extends T> src) {
        for (int i = 0; i < src.size(); i++) {
            dest.set(i, src.get(i));
        }
    }

    // ---------------------------------------------------- 7. List<?> 的限制
    private static void wildcardUnbounded() {
        System.out.println("\n=== 7. List<?> 和 List<Object> 的区别 ===");
        System.out.println("| 写法         | 能接收什么            | 能 add 吗        |");
        System.out.println("|--------------|-----------------------|------------------|");
        System.out.println("| List<Object> | 只能是 List<Object>   | 能 add 任何对象  |");
        System.out.println("| List<?>      | 任何 List             | 只能 add null    |");
        System.out.println("| List         | 任何 List（裸类型）   | 能 add，但无检查 |");

        List<?> any = List.of(1, 2, 3);
        System.out.println("\nList<?> 能做什么：");
        System.out.println("  size()        = " + any.size());
        System.out.println("  get(0)        = " + any.get(0) + "（静态类型是 Object）");
        System.out.println("  contains(1)   = " + any.contains(1) + "（contains 收 Object，所以可以）");
        System.out.println("  isEmpty()     = " + any.isEmpty());
        System.out.println("  add(x)        -> 编译错误（除了 null）");
        System.out.println("\n所以 List<?> 适合写「只读取、不修改」的工具方法，");
        System.out.println("比如打印、求 size、判空、复制出去。");
    }

    // ---------------------------------------------------------- 8. 类型擦除
    private static void typeErasure() {
        System.out.println("\n=== 8. 类型擦除：泛型只存在于编译期 ===");
        List<String> strings = new ArrayList<>();
        List<Integer> integers = new ArrayList<>();
        System.out.println("List<String>  的 getClass() = " + strings.getClass().getName());
        System.out.println("List<Integer> 的 getClass() = " + integers.getClass().getName());
        System.out.println("两者 getClass() 相同？" + (strings.getClass() == integers.getClass()));
        System.out.println("\n编译后泛型信息被擦除，运行时只剩 ArrayList。由此导致：");

        System.out.println("\n  a) 不能用 instanceof 判断具体泛型");
        System.out.println("     if (list instanceof List<String>)   // 编译错误");
        System.out.println("     if (list instanceof List<?>)        // 只能这样");
        System.out.println("     实测：strings instanceof List<?> = " + (strings instanceof List<?>));

        System.out.println("\n  b) 可以用反射绕过泛型检查（所以泛型不是运行时的安全保障）");
        try {
            @SuppressWarnings({"rawtypes", "unchecked"})
            List rawRef = strings;
            rawRef.add(123);                        // 绕过编译检查
            System.out.println("     通过裸类型往 List<String> 里塞了个 Integer："
                    + strings + "，size = " + strings.size());
            String s = strings.get(0);              // 这里才炸
            System.out.println("     居然取出来了：" + s);
        } catch (ClassCastException e) {
            System.out.println("     再 get(0) 当 String 用 -> ClassCastException");
            System.out.println("     说明：编译器在 get 的位置悄悄插入了强转");
        }

        System.out.println("\n  c) 重载不能只靠泛型参数区分");
        System.out.println("     void f(List<String> l) {}");
        System.out.println("     void f(List<Integer> l) {}   // 编译错误：擦除后签名一样");

        System.out.println("\n  d) 不能 new T[] 或 new ArrayList<T>()... 之类，因为运行时不知道 T 是谁");
        System.out.println("     这就是为什么 toArray 需要你传一个数组或 String[]::new 进去");
    }
}
