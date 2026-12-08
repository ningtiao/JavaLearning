// 2026-11-21

# Java 基础之 List 集合

> 这是一份精简版，只留下**日常真正会用到的**和**真正会踩的**。顺序由浅入深：
> 先会用，再知道选哪个实现类，最后躲开那几个会写出线上 bug 的坑。
>
> 文中标注「实测」的数字来自 JDK 21.0.11 / macOS / 12 核。
> 完整可运行代码（17 个程序）在 [`demo/list/`](demo/list/README.md)。

---

## 目录

1. [List 是什么：一个会自己长大的数组](#1-list-是什么一个会自己长大的数组)
2. [会用：增删改查和遍历](#2-会用增删改查和遍历)
3. [选哪个实现类](#3-选哪个实现类)
4. [ArrayList 的扩容](#4-arraylist-的扩容)
5. [坑一：遍历中删元素](#5-坑一遍历中删元素)
6. [坑二：视图不是拷贝](#6-坑二视图不是拷贝)
7. [坑三：remove 的重载](#7-坑三remove-的重载)
8. [坑四：toArray 的类型](#8-坑四toarray-的类型)
9. [排序](#9-排序)
10. [查找：全靠 equals](#10-查找全靠-equals)
11. [线程安全](#11-线程安全)
12. [速查表](#12-速查表)
13. [最后十条](#13-最后十条)

---

## 1. List 是什么：一个会自己长大的数组

Java 本来就有数组，为什么还要 List？因为数组有三个硬伤。

**一、长度定死了。** 想多放一个元素，只能新建数组再拷过去：

```java
String[] arr = new String[3];
arr[3] = "赵六";              // ArrayIndexOutOfBoundsException
```

List 直接 `add`，容量不够它自己扩，你不用管。

**二、删中间元素要自己搬数据。** 删掉数组下标 1，后面的元素得全部往前挪，而且 `arr.length`
不会变，"实际有几个元素"只能自己记一个变量去维护。List 的 `size()` 永远是真实个数。

**三、常用操作全要自己写。** `contains`、`indexOf`、`sort`、`removeIf` 数组都没有，
连 `toString()` 打出来都是地址（要用 `Arrays.toString`）。

### 那数组什么时候还用

基本只有一个场景：**元素是基本类型，而且数量极大**。

```java
int[] nums = new int[10_000_000];        // 每个 4 字节，共 40 MB
List<Integer> list = new ArrayList<>();  // 每个 Integer 是对象，开销约 4 倍
```

千万级的数值计算用 `int[]`，其余一律用 List。

### List 的三个特征

| 特征 | 含义 |
|---|---|
| **有序** | 指**插入顺序被保留**，不是"排好序了"。放进去 A、B、C，取出来就是 A、B、C |
| **可重复** | `[A, A, A]` 是合法的 List |
| **有下标** | 能 `get(0)`、`set(2, x)`。`Set` 和 `Map` 都没有下标 |

这三条就是 List 和 Set 的全部区别：

```java
List<String> list = new ArrayList<>(List.of("B", "A", "B"));
Set<String>  set  = new HashSet<>(List.of("B", "A", "B"));
System.out.println(list);   // [B, A, B]   顺序和重复都留着
System.out.println(set);    // [A, B]      顺序丢了，重复去掉了
```

### 变量声明成接口类型

```java
List<String> list = new ArrayList<>();        // 推荐
ArrayList<String> list = new ArrayList<>();   // 一般不这么写
```

方法的参数和返回值尤其要用 `List`，否则写成 `ArrayList` 的话，
调用方传 `List.of(...)` 的结果就编译失败。

---

## 2. 会用：增删改查和遍历

### 增

```java
List<String> list = new ArrayList<>();
list.add("A");                    // 尾部追加
list.add(1, "X");                 // 下标插入，原位置及之后的元素右移
list.addAll(List.of("D", "E"));   // 批量追加
```

`add(index, e)` 的合法下标是 `[0, size]`，等于 `size` 就是尾部追加。
注意 `set` 不一样，它的合法范围是 `[0, size-1]`，`set(size, x)` 会越界。

### 删

```java
list.remove(1);              // 按下标删，返回被删掉的元素
list.remove("B");            // 按对象删，返回 boolean，只删第一个匹配项
list.removeIf(s -> ...);     // 按条件删，删掉所有匹配项
list.clear();                // 清空
```

两个要点：`remove(Object)` 只删**第一个**匹配项；删不存在的元素不抛异常，返回 `false`。

### 改

```java
String old = list.set(1, "B");            // 替换，返回旧值
list.replaceAll(String::toUpperCase);     // 全部替换
```

### 查

```
列表              : [A, B, C, B]
get(2)            : C
size() / isEmpty(): 4 / false
contains("B")     : true
indexOf("B")      : 1（第一次出现）
lastIndexOf("B")  : 3（最后一次出现）
indexOf("Z")      : -1（不存在返回 -1，不抛异常）
subList(1, 3)     : [B, C]（左闭右开，而且是视图，见第 6 节）
```

### 遍历

| 方式 | 什么时候用 |
|---|---|
| 增强 `for` | **默认用这个** |
| 普通 `for` | 需要下标参与逻辑 |
| `Iterator` | 要在遍历中删元素 |
| `forEach` + Lambda | 单行操作，函数式风格 |

增强 `for` 编译后就是 `Iterator`，两者完全等价：

```java
for (String s : list) { ... }
// 编译器展开成
for (Iterator<String> it = list.iterator(); it.hasNext(); ) {
    String s = it.next();
    ...
}
```

知道这一点，第 5 节的 `ConcurrentModificationException` 就好理解了。

### JDK 21 新增的三个方法

```java
list.getFirst();     // 以前写 get(0)
list.getLast();      // 以前写 get(size()-1)
list.reversed();     // 反转视图，原列表不变
```

`reversed()` 返回**视图**，和 `Collections.reverse(list)`（原地反转）不是一回事。
空列表上 `getFirst()` 抛 `NoSuchElementException`，不是返回 `null`。

---

## 3. 选哪个实现类

| 实现类 | 底层 | 结论 |
|---|---|---|
| **`ArrayList`** | 动态数组 | **默认选它，95% 的场景** |
| `LinkedList` | 双向链表 | 基本不用了 |
| `Vector` / `Stack` | 数组 + 方法级 synchronized | 新代码不要用 |
| `CopyOnWriteArrayList` | 写时复制 | 只在"读极多写极少"时用 |

### 为什么 LinkedList 基本不用了

**第一，`get(i)` 是 O(n)。** 链表要从头一个个走过去。实测 10 万个元素用下标 `for` 遍历：

```
ArrayList  :     2 ms
LinkedList :  6147 ms    （慢 2655 倍）
```

整个循环从 O(n) 退化成 O(n²)。改成增强 `for` 只要 3 ms——
**遍历 `LinkedList` 绝不能用下标 for。**

**第二，"链表中间插入快"是个误解。** 实测在中间插 2 万次：

```java
list.add(list.size() / 2, e);
```

```
ArrayList  :    51 ms
LinkedList :  1351 ms    （ArrayList 快 26 倍）
```

和"常识"完全相反。原因：链表插入本身是 O(1)，但**走到插入点是 O(n)**；
数组定位是 O(1)，搬数据走的是 `System.arraycopy`——一条编译成 CPU 块内存复制指令的
native 方法，"移动 5 万个连续引用"比"跳转 2.5 万次指针"反而更快。

那句话完整的说法是：**链表插删快的前提是你已经持有那个位置的迭代器。**
只要还需要按下标定位，优势就被定位的 O(n) 吃掉了。实测先 `listIterator(n/2)`
定位好再连续插，`LinkedList` 才快 42 倍——但这个场景在实际项目里极少见。

**第三，要队列和栈的话 `ArrayDeque` 更快。** 实测 200 万次入队出队：

```
ArrayDeque :   71 ms
LinkedList :  372 ms
```

### 为什么 Vector / Stack 不用了

`Vector` 给每个方法都加了 `synchronized`，但**这挡不住组合操作**：

```java
if (!v.contains(x)) {
    v.add(x);
}
```

两次调用各自加锁，中间锁是释放的。实测 20 个线程并发跑这段：

```
期望 200 个不重复元素，实际 size = 213，去重后 = 200   <- 出现重复
```

"每个方法都加锁"给的是**虚假的安全感**：它只保证单个方法原子，
而业务逻辑总是由多个方法调用组成的。要正确还得自己 `synchronized` 包住整段——
那方法锁就纯属多余开销。

`Stack` 还有个实打实的坑：**遍历顺序和弹栈顺序相反**，而且不报错。

```
增强 for 遍历 : 第1个进 第2个进 第3个进   <- 从栈底往上
实际弹栈顺序  : 第3个进 第2个进 第1个进   <- 正好反过来
```

换成 `ArrayDeque`，遍历顺序就和弹栈一致了。

### CopyOnWriteArrayList：写一次复制整个数组

```java
public boolean add(E e) {
    synchronized (lock) {
        Object[] es = Arrays.copyOf(getArray(), len + 1);   // 整个数组复制一份
        es[len] = e;
        setArray(es);                                       // array 字段是 volatile
    }
}
```

实测 2 万次 `add` 比 `ArrayList` 慢约 261 倍，而 `get` 基本没差距。
适合监听器列表、白名单这种"启动时写一次、之后一直读"的场景，
**不要用它收集并发任务的结果**。

### 选型

```
需要下标 / 要保留重复 / 要保留顺序
├─ 单线程（95%）        -> ArrayList
├─ 读极多写极少          -> CopyOnWriteArrayList
└─ 读写都多              -> ArrayList + 自己加锁
只在两端操作（队列 / 栈）  -> ArrayDeque
需要去重                  -> LinkedHashSet（保序）/ HashSet
需要按 key 查找           -> HashMap
需要自动排序              -> TreeSet / TreeMap
```

> 上面所有毫秒数只说明量级，换机器和 JDK 版本都会变。稳定的是方向：
> `LinkedList.get(i)` 一定远慢于 `ArrayList.get(i)`，
> `CopyOnWriteArrayList` 的写一定远慢于读。

---

## 4. ArrayList 的扩容

`ArrayList` 内部就是一个 `Object[]` 加一个 `size`。要分清两个概念：

- **size**：实际放了几个元素，就是 `size()` 的返回值
- **capacity**：底层数组的长度，外部看不到

用反射读真实容量，实测连续 add 40 个元素：

```
new ArrayList<>() 初始容量 = 0      <- 不是 10！
第  1 个元素时： 0 -> 10
第 11 个元素时：10 -> 15
第 16 个元素时：15 -> 22
第 23 个元素时：22 -> 33
第 34 个元素时：33 -> 49
```

两个要点：

**一、`new ArrayList<>()` 的初始容量是 0。** 构造时只是指向一个长度 0 的共享空数组，
第一次 `add` 才分配长度 10 的数组。这叫懒加载——很多 List 创建后从没放过东西。

**二、之后每次扩容到 1.5 倍。**

```java
int newCapacity = oldCapacity + (oldCapacity >> 1);   // >> 1 等价于除以 2
```

容量序列：`0 → 10 → 15 → 22 → 33 → 49 → 73 → 109 → ...`

为什么不是 2 倍（`Vector` 的做法）？2 倍扩容次数少但浪费内存——1001 个元素会占 2000 个槽位。
1.5 倍是空间和时间的折中。

### 知道大概数量就把容量传进去

扩容要新建数组 + 整体拷贝。实测装 300 万个元素：

```
new ArrayList<>()        :  135 ms（扩容约 32 次）
new ArrayList<>(3000000) :   67 ms（0 次扩容）
```

```java
List<Order> orders = new ArrayList<>(rows.size());   // 零成本的好习惯
```

---

# 四个必踩的坑

前面的内容读完能让你**会用** List，这一部分决定你**会不会写出线上 bug**。

## 5. 坑一：遍历中删元素

这是 List 事故里最高频的一类。

### 现象一：抛 ConcurrentModificationException

```java
List<String> list = new ArrayList<>(List.of("A", "B", "删", "C", "D"));
for (String s : list) {
    if ("删".equals(s)) {
        list.remove(s);       // 抛 ConcurrentModificationException
    }
}
```

异常名里有 `Concurrent`，但**这是单线程代码**。它的真正含义是
"集合在迭代期间被结构性修改了"，和多线程没有必然关系。

### 现象二（更危险）：不抛异常，但漏删

```java
List<String> a = new ArrayList<>(List.of("A", "B", "删", "删"));
for (String s : a) {
    if ("删".equals(s)) {
        a.remove(s);
    }
}
// 结果：[A, B, 删]   <- 没报错，但只删掉一个！
```

下标 `for` 正序删也一样会跳过相邻的重复元素，而且不报错。

**这种才真要命。** 抛异常至少立刻暴露问题，静默漏删会一路带着错误数据跑下去，
测试数据凑巧的话功能看起来完全正常。

### 原理

`ArrayList` 有个字段 `modCount` 记"结构被改过几次"，`add` / `remove` / `clear` 都会让它 +1，
`set` 不会。创建迭代器时把当前值抄一份存为 `expectedModCount`，之后每次 `next()` 都对一下：

```java
if (modCount != expectedModCount) throw new ConcurrentModificationException();
```

直接调 `list.remove()` 只改 `modCount`，两个数对不上就抛异常。

那为什么删倒数第二个不抛？看 `hasNext`：

```java
public boolean hasNext() {
    return cursor != size;      // 注意是 !=，不是 <
}
```

走查 `[A, B, 删, 删]`：返回下标 2 的"删"之后 `cursor = 3`、`size = 4`，
删掉一个后 `size` 变成 3，`hasNext()` 判断 `3 != 3` 为 false，循环直接结束——
`next()` 再没执行过，检查根本没机会跑。

**"漏删"和"抛异常"是同一个 bug 的两种表现**，取决于被删元素的位置。
所以 `ConcurrentModificationException` 是"尽力而为"的检测，JDK 文档明确说它**不保证**能检测到。
`try-catch` 住它只会掩盖问题。

### 正确写法

```java
// 1. removeIf —— 首选，一行搞定
list.removeIf(s -> "删".equals(s));

// 2. Iterator.remove —— 删的同时还要做别的事（记日志、发消息）
Iterator<String> it = list.iterator();
while (it.hasNext()) {
    if ("删".equals(it.next())) {
        it.remove();              // 它会同步更新 expectedModCount
    }
}

// 3. 倒序下标 —— 需要下标参与判断
for (int i = list.size() - 1; i >= 0; i--) {
    if ("删".equals(list.get(i))) list.remove(i);
}

// 4. Stream 过滤生成新列表 —— 不想动原列表
List<String> result = list.stream().filter(s -> !"删".equals(s)).toList();
```

### 一句话

**遍历中改【值】可以，改【结构】不行。**

`set` / `replaceAll` 不改变结构，`modCount` 不变，所以是安全的；`add` / `remove` 都会炸。

---

## 6. 坑二：视图不是拷贝

**List 的大部分复杂性来自一件事：很多 API 返回的是视图，不是拷贝。**
视图不存数据，只是指向原列表的一个窗口，双向联动。

### subList 是视图

```java
List<String> parent = new ArrayList<>(List.of("A", "B", "C", "D", "E"));
List<String> sub = parent.subList(1, 4);     // [B, C, D]，左闭右开

sub.set(0, "改了");
// parent -> [A, 改了, C, D, E]     改子列表写穿到了原列表

parent.add("F");
System.out.println(sub);            // ConcurrentModificationException
```

改原列表的**结构**，子列表立刻失效（同样是 `modCount` 校验）；改值不影响。

视图特性也有正当用法，一行删掉一整段：

```java
list.subList(2, 5).clear();                       // 删掉下标 2,3,4
list.subList(keep, list.size()).clear();          // 只保留前 keep 个
```

**但它还会导致内存泄漏：**

```java
List<String> loadAndTakeFirst3() {
    List<String> huge = loadMillionRows();   // 100 万行
    return huge.subList(0, 3);               // 只要 3 条
}
```

调用方以为自己只持有 3 个元素，实际整个 100 万行的数组都被钉在堆里回收不掉。

**判断口诀：** 只在当前方法里读一下，直接用 `subList`；
要往外返回或长期持有，必须 `new ArrayList<>(...)` 或 `List.copyOf(...)` 包一层。

### Collections.unmodifiableList 也是视图

```java
List<String> origin = new ArrayList<>(List.of("A", "B", "C"));
List<String> view = Collections.unmodifiableList(origin);

view.add("X");           // UnsupportedOperationException
origin.add("偷偷加的");   // 但这个可以
System.out.println(view);   // [A, B, C, 偷偷加的]   <- 视图跟着变了
```

它只阻止通过这个引用修改，不阻止通过原引用修改。
**把它当"不可变快照"返回给调用方是不安全的。** 要防御性返回，先拷贝再包不可变：

```java
return List.copyOf(internalList);
```

### Arrays.asList 和原数组联动

它返回的不是 `java.util.ArrayList`，而是 `Arrays` 的一个内部类，一个"套在数组外面的壳"：

```java
ArrayList<String> l = (ArrayList<String>) Arrays.asList("A");   // ClassCastException
```

```java
String[] arr = {"A", "B", "C"};
List<String> list = Arrays.asList(arr);
list.set(0, "改列表");
// arr -> [改列表, B, C]     数组跟着变了，反过来也一样
list.add("D");               // UnsupportedOperationException（长度固定）
```

注意 `set` 是**允许**的——底层数组长度改不了，但每个位置的值能改。
这是它和 `List.of()` 的关键区别，也是 `Arrays.asList(3,1,2).sort(null)` 能成功
而 `List.of(3,1,2).sort(null)` 抛异常的原因。

还有一个常踩的：传基本类型数组进去会得到 `size=1` 的列表。

```java
int[] nums = {1, 2, 3};
Arrays.asList(nums).size();      // 1！元素是整个 int[] 对象
Arrays.stream(nums).boxed().toList();   // 正确写法
```

因为 `asList(T... a)` 的 `T` 必须是引用类型，`int[]` 本身就是一个对象。

### 五种写法对比

| 写法 | add / remove | set | 拷贝数据 | 允许 null |
|---|---|---|---|---|
| `new ArrayList<>()` | 可以 | 可以 | — | 可以 |
| `Arrays.asList(arr)` | 抛异常 | **可以** | **不拷贝** | 可以 |
| `List.of(...)` | 抛异常 | 抛异常 | 拷贝 | **不可以** |
| `List.copyOf(src)` | 抛异常 | 抛异常 | 拷贝 | 不可以 |
| `Collections.unmodifiableList(src)` | 抛异常 | 抛异常 | **不拷贝** | 看源列表 |

默认选择：要可变 → `new ArrayList<>()`；要常量 → `List.of()`；对外返回快照 → `List.copyOf()`。

### 两个补充

**`List.of()` 不允许 `null`，连 `contains(null)` 都抛 NPE**（`ArrayList` 是正常返回 `false` 的）。

**"不可变"只保证列表结构，不保证元素内容：**

```java
List<StringBuilder> list = List.of(sb1, sb2);
sb1.append("-被改了");          // 完全合法，列表内容变了
```

要真正的深层不可变，元素类型本身也得不可变——用 `String`、`Integer`、`record`。

**方法返回空结果时返回 `List.of()`，不要返回 `null`。** 调用方可以直接遍历，
循环执行 0 次，不用写一堆判空。这条习惯能消掉相当一部分 NPE。

---

## 7. 坑三：remove 的重载

`List` 有两个 `remove`：

```java
E remove(int index);         // 按下标删
boolean remove(Object o);    // 按元素删
```

元素类型是 `Integer` 时极易混淆：

```java
List<Integer> list = new ArrayList<>(List.of(10, 20, 30));
list.remove(1);     // 删的是【下标 1】，结果 [10, 30]，不是删值为 1 的元素
```

编译器的规则是优先选"不需要装箱"的那个：`remove(1)` 精确匹配 `remove(int)`。
**危险之处在于代码能编译、能运行、不报错，只是删错了元素。**

变量的声明类型会改变调用目标：

```java
int value = 10;
list.remove(value);        // 走 remove(int)，当成下标 10 -> IndexOutOfBoundsException

Integer boxed = 10;
list.remove(boxed);        // 走 remove(Object)，按值删 -> [20, 30]
```

**按值删一律写 `removeIf`**，它根本不参与重载决议，没有歧义空间，还能一次删掉所有匹配项：

```java
list.removeIf(x -> x == 10);
list.remove(Integer.valueOf(10));    // 或者这样，只删第一个
```

好消息是只有 `remove` 有这个问题。`indexOf` / `contains` / `get` / `set`
都没有两个版本，不会出事。

### 顺带：Long 和 Integer 混用

```java
List<Integer> list = new ArrayList<>(List.of(1, 2, 3));
list.contains(1L);            // false！而且不报错
list.removeAll(List.of(1L));  // 什么都没删
```

`Integer.equals(Long)` 永远是 `false`。这在实际项目里是高发区：
数据库主键 `bigint` 对应 `Long`，前端传的数字被 JSON 库解析成 `Integer`，
两边一比永远 `false`，而且悄无声息。

> 另外：`ArrayList` 允许存 `null`，但每个消费方都得记得判空，排序时还会直接 NPE。
> **建议 List 里不要放 `null`。**

---

## 8. 坑四：toArray 的类型

```java
String[] arr = (String[]) list.toArray();     // 能编译，运行时必炸
```

`toArray()` 的运行时类型是 `Object[]`，而 `Object[]` 不是 `String[]` 的子类型。
根本原因是**类型擦除**：运行时 JVM 不知道这个 List 装的是 `String`。

正确写法：

```java
String[] a = list.toArray(String[]::new);     // JDK 11+，最推荐
String[] b = list.toArray(new String[0]);     // 经典写法
```

传进去的数组**一律写长度 0**：最简洁，现代 JVM 下不比 `new String[size()]` 慢，
而且传 `new String[5]` 给 3 个元素的列表，会得到 `[A, B, C, null, null]`。

基本类型只能走 Stream：

| 转换 | 写法 |
|---|---|
| `List<T>` → `T[]` | `list.toArray(T[]::new)` |
| `List<Integer>` → `int[]` | `list.stream().mapToInt(i -> i).toArray()` |
| `int[]` → `List<Integer>` | `Arrays.stream(arr).boxed().toList()` |
| `T[]` → 可变 `List<T>` | `new ArrayList<>(Arrays.asList(arr))` |

> `new ArrayList<>(nested)` 只拷贝**外层**，内层 List 还是共享的同一个对象。
> 要独立得逐层拷：`origin.stream().map(ArrayList::new).toList()`。

---

## 9. 排序

### 两种方式

**`Comparable`**：给类定义一个天然顺序，之后 `list.sort(null)` 就按它排。

```java
record Student(String name, int score, int age) implements Comparable<Student> {
    public int compareTo(Student o) { return Integer.compare(this.score, o.score); }
}
```

`compareTo` 只看返回值的**符号**：小于返负、相等返 0、大于返正。
没实现 `Comparable` 的类直接 `sort` 会在**运行时**抛 `ClassCastException`，编译期不报错。

**`Comparator`**：临时指定另一种顺序，日常用得更多。

```java
list.sort(Comparator.comparingInt(Student::score).reversed());   // 按分数降序
list.sort(Comparator.comparing(Student::name));                  // 按姓名
```

优先用 `comparingInt` / `comparingLong` / `comparingDouble`，
`comparing` 会给每次比较都装箱一次。

### reversed() 的位置很关键

这是高频错误点。要实现"分数降序、同分按年龄升序"：

```java
// 对：reversed 只作用在 score 上
Comparator.comparingInt(Student::score).reversed().thenComparingInt(Student::age)

// 错：两个字段都反了
Comparator.comparingInt(Student::score).thenComparingInt(Student::age).reversed()
```

**`reversed()` 作用在它左边的【整个】比较器上。**

### 两个必须避免的写法

**一、不要用相减实现 compare。**

```java
(a, b) -> a - b        // int 相减会溢出，符号就反了
```

```
a = 2147483647, b = -10
a - b                = -2147483639   <- 溢出成负数，判断为 a < b，错
Integer.compare(a, b) = 1            <- 正确
```

浮点数更不能相减，因为有 `NaN` 和 `±0.0`。
**永远用 `Integer.compare` / `Long.compare` / `Double.compare`。**

**二、不要写 `a > b ? 1 : -1`。** 相等时它返回 -1，违反了"相等必须返回 0"。
危险的是它不一定立刻报错，实测（故意制造大量重复值）：

```
  20 个元素，跑 20 次： 0 次抛异常
 100 个元素，跑 20 次： 6 次抛异常   -> Comparison method violates its general contract!
1000 个元素，跑 20 次：20 次抛异常
```

元素少于 32 个时 TimSort 走插入排序，不做契约检查。
**这就是为什么这类 bug 总是开发环境测不出来、上线后数据量涨上去才爆。**

### 几个实用点

```java
list.sort(cmp);                              // 原地排序，JDK 8+，推荐
Collections.sort(list);                      // 老 API，内部就是调上面那个
list.stream().sorted().toList();             // 生成新列表，原列表不变

// 字段可能为 null 时
list.sort(Comparator.comparing(Item::price, Comparator.nullsLast(Comparator.naturalOrder())));

// 中文按拼音排，否则是按 Unicode 码点
list.sort(Comparator.comparing(Student::name, Collator.getInstance(Locale.CHINA)));
```

`List.sort` 用 TimSort，**保证稳定**（相等元素的相对顺序不变）。
稳定性的实用价值：可以分多次排序来实现多字段排序，先排次要字段，再排主要字段。

对 `List.of(...)` 排序会抛 `UnsupportedOperationException`，先 `new ArrayList<>()` 拷一份。

---

## 10. 查找：全靠 equals

没重写 `equals` 的类，所有查找方法都"查不到"：

```java
class BadUser { final String name; /* 没重写 equals */ }

list.contains(new BadUser("张三"));   // false，明明内容一样
list.indexOf(new BadUser("张三"));    // -1
```

因为 `Object.equals` 比的是内存地址。受影响的方法是一大串：

```
contains / containsAll / indexOf / lastIndexOf
remove(Object) / removeAll / retainAll
List.equals / Collections.frequency
```

**只要一个类的对象会被放进集合，就必须重写 `equals` 和 `hashCode`。**
用 `record` 最省事，它自动生成这两个方法。

### 按条件查找用 Stream

`equals` 只能查"完全相等"，按条件要用 Stream：

```java
Optional<Product> first = list.stream().filter(p -> p.price() > 100).findFirst();
List<Product> all = list.stream().filter(p -> "电子".equals(p.category())).toList();
boolean any = list.stream().anyMatch(p -> p.price() > 1000);
Optional<Product> min = list.stream().min(Comparator.comparingDouble(Product::price));
```

`anyMatch` / `findFirst` 这些都是短路操作，找到结论就停。
返回 `Optional` 的好处是编译器强迫你处理"没找到"的情况。

### 频繁查找就换数据结构

实测在 10 万个元素里查最后一个，重复 2 万次：

```
ArrayList.contains :  1290 ms    （O(n)）
HashSet.contains   :   266 μs    （O(1)，相差约 4800 倍）
```

反复按 key 查找，就先建索引。实测 5 万个用户查 2000 次：

```
List + stream().filter :  512 ms
先建 Map 再 get         :    0 ms
```

```java
// 坏：O(n*m)，循环里最常见的性能问题之一
for (Order o : orders) {
    User u = users.stream().filter(x -> x.id() == o.userId()).findFirst().orElse(null);
}

// 好：O(n+m)
Map<Long, User> index = users.stream().collect(Collectors.toMap(User::id, u -> u));
for (Order o : orders) {
    User u = index.get(o.userId());
}
```

**这是数据结构问题，优化循环写法没用。** 判断标准是查找次数：只查一两次直接遍历，
查很多次就先建 `Map`。

> `Collectors.toMap` 遇到重复 key 会抛 `IllegalStateException`，
> 用三参数版本指定合并策略：`toMap(User::id, u -> u, (a, b) -> a)`。

另外 `Collections.binarySearch` 要求列表**必须已排序**，否则它会安静地返回错误答案，不抛异常。
而且它在 `LinkedList` 上没有意义（实测 10 万元素查 1 万次要 3852 ms，`ArrayList` 只要 4 ms）。

---

## 11. 线程安全

### ArrayList 并发写一定出错

10 个线程各 `add` 1 万个元素，期望 size = 100000，实测：

```
第 1 轮：size = 14580，null 空洞 43 个
第 2 轮：size = 17482，null 空洞 765 个
第 3 轮：size = 22974，null 空洞 350 个
```

数字每次都不一样，稳定的是"结果一定不对"。三种故障：size 偏小、出现 `null` 空洞、
`ArrayIndexOutOfBoundsException`。

原因是 `add` 的两步不是原子的：

```java
elementData[size] = e;   // 第一步
size = size + 1;         // 第二步
```

A 和 B 同时看到 `size = 5`，两个都写下标 5（后者覆盖前者），然后 size 变成 7——
丢了一个元素，下标 6 从没被写过，留下一个 `null`。

### 三种解法

| 做法 | 结论 |
|---|---|
| 自己 `synchronized` 包住 | 正确，而且**组合操作也能保证原子**。缺点是容易漏加 |
| `Collections.synchronizedList` | 等价于 `Vector`：组合操作仍不安全，而且**遍历必须自己加锁**，否则抛 CME |
| `CopyOnWriteArrayList` | 正确，永不抛 CME，但写是 O(n)，只适合读多写极少 |

**最优先的思路是【不共享】：** 每个线程算自己的局部 List，最后在主线程合并，
完全不需要同步。

```java
// 并行流的正确写法：没有共享可变状态
List<Integer> ok = stream.parallel().filter(...).toList();

// 错误写法：实测 size = 28566（期望 100000），丢数据
List<Integer> bad = new ArrayList<>();
stream.parallel().forEach(bad::add);
```

**`forEach` + 共享容器是并行流最常见的误用**，要收集结果就用 `collect` / `toList`。

### 最该记住的一条

```java
@Service
class OrderService {
    private final List<Order> cache = new ArrayList<>();   // 并发 bug 的温床
}
```

**Spring 的 `@Service` / `@Controller` 默认是单例，被所有请求线程共享。**
在里面放可变的成员 List 就是一个并发 bug，而且本地单并发测试 100% 测不出来，
上线后在流量高峰随机出现，很难复现。

局部变量天然安全（每次调用都是新的，不被共享），成员变量尤其 `static` 是危险区。

---

## 12. 速查表

### 创建

| 需求 | 写法 |
|---|---|
| 空的可变列表 | `new ArrayList<>()` |
| 知道大概容量 | `new ArrayList<>(1000)` |
| 带初始元素且可变 | `new ArrayList<>(List.of("A", "B"))` |
| 不可变常量 | `List.of("A", "B")` |
| 不可变拷贝（对外返回） | `List.copyOf(src)` |
| 空列表（作为返回值） | `List.of()` |

### 常用操作

| 操作 | 方法 |
|---|---|
| 下标插入 | `add(i, e)`，范围 `[0, size]` |
| 替换 | `set(i, e)`，范围 `[0, size-1]` |
| 按条件删 | `removeIf(x -> ...)` |
| 全部替换 | `replaceAll(x -> ...)` |
| 交集 / 差集 | `retainAll(other)` / `removeAll(other)`（都是原地改） |
| 排序 | `list.sort(cmp)` |
| 首尾 | `getFirst()` / `getLast()`（JDK 21） |
| 反转 | `Collections.reverse(list)` 原地 / `list.reversed()` 视图 |
| 去重 | `new LinkedHashSet<>(list)` |
| 建索引 | `list.stream().collect(toMap(X::id, x -> x, (a,b) -> a))` |
| 拼字符串 | `String.join(", ", list)` |
| 嵌套扁平化 | `nested.stream().flatMap(List::stream).toList()` |

### 五组"看起来一样其实不一样"

| A | B | 差别 |
|---|---|---|
| `remove(1)` | `remove(Integer.valueOf(1))` | 按下标 vs 按值 |
| `Arrays.asList(arr)` | `List.of(arr)` | 可 `set` + 联动数组 vs 完全不可变 |
| `unmodifiableList(src)` | `List.copyOf(src)` | 视图（跟着变） vs 拷贝 |
| `subList(a, b)` | `new ArrayList<>(subList(a, b))` | 视图（双向联动） vs 独立 |
| `Collections.reverse(l)` | `l.reversed()` | 原地修改 vs 返回视图 |

### 四个必须认识的异常

| 异常 | 什么时候抛 |
|---|---|
| `ConcurrentModificationException` | 迭代期间增删元素（单线程也会） |
| `UnsupportedOperationException` | 对不可变 / 定长列表做不支持的操作 |
| `IndexOutOfBoundsException` | 下标越界，`set(size)` 也算 |
| `IllegalArgumentException: Comparison method violates...` | 比较器违反契约，且元素 ≥ 32 个 |

---

## 13. 最后十条

**一句话总结：List 的全部复杂性来自它是可变的，而很多 API 返回的是视图而不是拷贝。**

1. **默认用 `ArrayList`。** 别因为听说"链表增删快"就用 `LinkedList`（按下标插实测反而慢 26 倍）。
2. **遍历中删元素用 `removeIf`。** 用增强 for + `list.remove()` 的后果是抛 CME
   **或者静默漏删**，取决于元素位置。
3. **遍历中改值可以，改结构不行。** `set` / `replaceAll` 安全，`add` / `remove` 会炸。
4. **`List<Integer>` 上按值删必须写 `removeIf`。** `remove(1)` 删的是下标。
5. **`Arrays.asList()` 不能 `add`，而且和原数组联动。** 要可变就 `new ArrayList<>()` 包一层。
6. **`subList()` 和 `unmodifiableList()` 都是视图。** 要往外返回必须拷贝，
   否则既会联动，又会把整个原列表钉在堆里。
7. **方法返回空结果时返回 `List.of()`，不要返回 `null`。**
8. **比较器永远用 `Integer.compare` / `Comparator.comparingInt`。** 手写 `a - b` 会溢出，
   手写 `a > b ? 1 : -1` 会在数据量大了之后抛契约异常。
9. **频繁 `contains` 就换 `Set`，反复按 key 查就先建 `Map`。** 实测差距四千倍以上。
10. **`@Service` 里不要放可变的成员 List。** 它是单例，被所有请求线程共享。

---

## 附：实测环境与配套代码

JDK 21.0.11（LTS）/ macOS / 12 核。文中"实测"的输出来自本机实际运行，但要分清三类数字：

- **每次都不同**：并发丢数据量、组合操作产生的重复数、比较器契约的触发次数
- **可比较但不固定**：各种耗时，只说明量级差异
- **稳定**：异常类型、容量序列（0→10→15→22→33→49）、各 API 的行为和返回值

**把一次运行的毫秒数当成固定值记下来，是学集合时最容易犯的错误。**

配套代码 17 个独立程序，在 [`demo/list/`](demo/list/README.md)：

```bash
cd demo/list/s03_traps
javac -encoding UTF-8 *.java
java IterationRemoveDemo
```

看 `ArrayList` 真实容量的那个要加参数：

```bash
java --add-opens java.base/java.util=ALL-UNNAMED ArrayListGrowthDemo
```

### 相关文档

- [Java 基础之包装类](Java基础之包装类.md) —— `Integer` 缓存池、装箱拆箱
- [Java 基础之 Object 类](Java基础之Object类.md) —— `equals` / `hashCode` 的正确重写
- [Java 基础之多线程](Java%20基础之多线程.md) —— 第 11 节的完整背景
