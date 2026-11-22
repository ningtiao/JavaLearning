// 2026-11-21

# Java 基础之 List 集合

> 面向初学者的入门讲解，但把实际工作中真正会踩的坑都讲到了。读完你应该能说清：
> List 和数组的分工、`ArrayList` 怎么扩容、为什么"`LinkedList` 中间插入快"是个误解、
> 遍历中删元素为什么会抛 `ConcurrentModificationException`、
> 为什么 `List<Integer>` 上的 `remove(1)` 删的是下标而不是值。
>
> 本文所有标注"实测"的输出都在 **JDK 21.0.11 / macOS / 12 核** 上实际运行得到，不是推测值。
> 配套可运行代码在 [`demo/list/`](demo/list/README.md)，共 17 个独立程序。

---

## 目录

**第一部分：入门**

1. [为什么需要 List](#1-为什么需要-list)
2. [集合框架里 List 的位置](#2-集合框架里-list-的位置)
3. [核心 API 速通](#3-核心-api-速通)

**第二部分：三个实现类**

4. [ArrayList：动态数组](#4-arraylist动态数组)
5. [LinkedList：双向链表](#5-linkedlist双向链表)
6. [Vector 与 Stack：为什么不用了](#6-vector-与-stack为什么不用了)
7. [性能横评与选型](#7-性能横评与选型)

**第三部分：六个必踩的坑**

8. [坑一：遍历中删除元素](#8-坑一遍历中删除元素)
9. [坑二：Arrays.asList](#9-坑二arraysaslist)
10. [坑三：不可变 ≠ 不可修改视图](#10-坑三不可变--不可修改视图)
11. [坑四：subList 是视图](#11-坑四sublist-是视图)
12. [坑五：remove 的重载陷阱](#12-坑五remove-的重载陷阱)
13. [坑六：toArray 的类型](#13-坑六toarray-的类型)

**第四部分：排序、查找、并发**

14. [排序](#14-排序)
15. [查找](#15-查找)
16. [线程安全](#16-线程安全)

**第五部分：补充与收尾**

17. [泛型与通配符](#17-泛型与通配符)
18. [综合案例](#18-综合案例)
19. [常见误区](#19-常见误区)
20. [分级练习题](#20-分级练习题)
21. [速查表](#21-速查表)
22. [一句话总结](#22-一句话总结)
23. [附：本文实测环境](#附本文实测环境)

---

# 第一部分：入门

## 1. 为什么需要 List

> 配套代码：[`s01_basics/ArrayVsListDemo.java`](demo/list/s01_basics/ArrayVsListDemo.java)

Java 本来就有数组，为什么还要 List？因为数组在三件事上很难用。

### 卡点一：长度定死了

```java
String[] arr = new String[3];
arr[0] = "张三";
arr[1] = "李四";
arr[2] = "王五";
arr[3] = "赵六";   // 运行时 ArrayIndexOutOfBoundsException
```

想加第 4 个人，只能新建一个更大的数组再拷过去：

```java
String[] bigger = new String[arr.length + 1];
System.arraycopy(arr, 0, bigger, 0, arr.length);
bigger[arr.length] = "赵六";
arr = bigger;
```

三行代码，而且每加一个元素都要重来一遍。List 是一行：

```java
List<String> list = new ArrayList<>();
list.add("张三");
list.add("李四");
list.add("王五");
list.add("赵六");    // 容量不够它自己扩，你不用管
```

### 卡点二：删除中间元素要自己搬数据

删掉数组下标 1 的元素，得把后面的全部往前挪，还要自己记住"有效长度"：

```java
String[] arr = {"张三", "李四", "王五", "赵六"};
int size = arr.length;
for (int i = 1; i < size - 1; i++) {
    arr[i] = arr[i + 1];    // 后面的往前挪
}
arr[size - 1] = null;       // 最后一格置空，否则残留重复数据
size--;                     // arr.length 不会变，只能自己维护一个 size
```

实测输出：

```
数组删除后底层  ：[张三, 王五, 赵六, null]
数组 arr.length = 4，但有效元素只有 3 个（长度和实际不一致）
List 删除后       ：[张三, 王五, 赵六]，size() = 3（始终一致）
```

**`arr.length` 和"实际有几个元素"从此不是一回事** —— 这个不一致要靠你自己在整个程序里维护。
List 的 `size()` 永远是真实元素个数。

### 卡点三：没有现成的操作

判断数组里有没有某个元素，要自己写循环。打印数组，直接 `toString()` 出来是地址：

```
数组直接打印：[Ljava.lan...（是地址，没法看）
数组要用 Arrays.toString：[张三, 李四, 王五]
List 直接打印：[张三, 李四, 王五]（重写了 toString）
```

`contains`、`indexOf`、`removeIf`、`sort`、`subList` 这些操作 List 全部内置。

### 那数组什么时候还用？

一个地方：**元素是基本类型且数量极大**。

```java
int[] nums = new int[10_000_000];              // 每个元素 4 字节，共 40 MB
List<Integer> list = new ArrayList<>();        // 每个 Integer 是对象：对象头 + 值 + 引用
```

`List<Integer>` 存的是 `Integer` 对象的引用，一个元素的实际内存占用是 `int` 的 4 倍左右。
千万级数据做数值计算时这个差距很要命，其余场景一律用 List。

> 另外两个小场景：方法的可变参数 `method(String... args)` 内部是数组；
> 二维矩阵运算习惯用 `int[][]`。

---

## 2. 集合框架里 List 的位置

```
                    Iterable（能被增强 for 遍历）
                        ↑
                   Collection
            ┌───────────┼───────────┐
            ↑           ↑           ↑
          List         Set        Queue
         有序可重复   无序不重复    先进先出
```

`Map` 不在这棵树上，它不继承 `Collection`。

### List 的三个定义性特征

| 特征 | 含义 |
|------|------|
| **有序** | 这里的"有序"指**插入顺序被保留**，不是"排好序"。放进去是 A、B、C，取出来就是 A、B、C |
| **可重复** | 同一个元素可以放多次，`[A, A, A]` 是合法的 List |
| **有下标** | 可以 `get(0)`、`set(2, x)`、`add(1, x)`。`Set` 和 `Map` 都没有下标 |

这三条合起来就是 List 和 Set 的全部区别：

```java
List<String> list = new ArrayList<>(List.of("B", "A", "B"));
Set<String>  set  = new HashSet<>(List.of("B", "A", "B"));
System.out.println(list);   // [B, A, B]   顺序保留，重复保留
System.out.println(set);    // [A, B]      顺序丢了，重复去掉
```

### 四个实现类

| 实现类 | 底层结构 | 线程安全 | 现在还用吗 |
|--------|---------|---------|-----------|
| **`ArrayList`** | 动态数组 | 否 | **默认选它，占 95% 的场景** |
| `LinkedList` | 双向链表 | 否 | 基本不用了，见第 5 节 |
| `Vector` | 动态数组 + 方法级 synchronized | 是（但不够） | 不要在新代码里用 |
| `CopyOnWriteArrayList` | 写时复制数组 | 是 | 读极多写极少时用 |

还有 `Arrays.asList()` 返回的 `Arrays$ArrayList` 和 `List.of()` 返回的 `ListN`，
它们也实现了 `List`，但行为和 `java.util.ArrayList` 差别很大（第 9、10 节专门讲）。

### 变量该声明成什么类型

```java
List<String> list = new ArrayList<>();        // 推荐：面向接口
ArrayList<String> list = new ArrayList<>();   // 一般不这么写
```

声明成 `List` 的好处是以后换实现只改一处。
**例外**：要用 `ensureCapacity()` / `trimToSize()` 时必须声明成 `ArrayList`，因为 `List` 接口没有这两个方法。

方法的**参数和返回值**尤其要用接口类型：

```java
void process(List<Order> orders)              // 好：调用方传什么实现都行
void process(ArrayList<Order> orders)         // 差：传 List.of(...) 的结果会编译失败
```

---

## 3. 核心 API 速通

> 配套代码：[`s01_basics/ListApiDemo.java`](demo/list/s01_basics/ListApiDemo.java)

按"增删改查批量"五类过一遍，每一类都给出实测输出。

### 增

```java
List<String> list = new ArrayList<>();
list.add("A");                    // 尾部追加
list.add(1, "X");                 // 下标插入，原位置及之后的元素右移
list.addAll(List.of("D", "E"));   // 批量追加
list.addAll(0, List.of("头1"));   // 指定位置批量插入
```

实测：

```
add 三次          : [A, B, C]
add(1, "X")       : [A, X, B, C]
addAll            : [A, X, B, C, D, E]
addAll(0, ...)    : [头1, 头2, A, X, B, C, D, E]
add(size(), ...)  : [头1, 头2, A, X, B, C, D, E, 尾]
add(100, ...)     : IndexOutOfBoundsException -> Index: 100, Size: 9
```

**`add(index, e)` 的合法下标是 `[0, size]`**，等于 `size` 时就是尾部追加。
这和 `set` 不一样，`set` 的合法范围是 `[0, size-1]`。

### 删

```java
list.remove(1);              // 按下标删，返回被删掉的元素
list.remove("B");            // 按对象删，返回 boolean，只删第一个匹配项
list.removeIf(s -> ...);     // 按条件删，JDK 8+
list.clear();                // 清空
```

实测：

```
原始              : [A, B, C, B, D]
remove(1)         : [A, C, B, D]，返回被删的 B
remove("B")       : [A, C, D]，返回 true（只删第一个匹配项）
remove("不存在")   : 返回 false（不抛异常）
removeIf(>=C)     : [A]
clear()           : []，isEmpty() = true
```

两个要点：

- `remove(Object)` 只删**第一个**匹配项，想删全部用 `removeIf`
- 删不存在的元素**不抛异常**，返回 `false`

`remove` 这两个重载是 List 最容易出错的地方，第 12 节专门讲。

### 改

```java
String old = list.set(1, "B");            // 替换，返回旧值
list.replaceAll(String::toUpperCase);     // 全部替换，JDK 8+
```

实测：

```
set(1, "B")       : [a, B, c]，返回旧值 b
replaceAll(大写)   : [A, B, C]
set(size(), ...)  : IndexOutOfBoundsException（和 add 不同，set 不能用 size）
```

### 查

```
列表              : [A, B, C, B]
get(2)            : C
size()            : 4
isEmpty()         : false
contains("B")     : true
indexOf("B")      : 1（第一次出现）
lastIndexOf("B")  : 3（最后一次出现）
indexOf("Z")      : -1（不存在返回 -1，不是异常）
subList(1, 3)     : [B, C]（左闭右开，是视图不是拷贝！）
```

`isEmpty()` 比 `size() == 0` 更推荐 —— 语义更直接，而且某些实现（如 `ConcurrentLinkedQueue`）
的 `size()` 是 O(n) 的，`isEmpty()` 是 O(1)。

### 批量运算（交并差）

```java
List<String> a = new ArrayList<>(List.of("A", "B", "C", "D"));
List<String> b = List.of("C", "D", "E");

new ArrayList<>(a).retainAll(b);   // 交集
new ArrayList<>(a).removeAll(b);   // 差集
new ArrayList<>(a).addAll(b);      // 并集（不去重）
```

实测：

```
retainAll 交集     : [C, D]
removeAll 差集     : [A, B]
addAll 并集(不去重) : [A, B, C, D, C, D, E]
containsAll       : true
equals            : true（元素相同且顺序相同才相等，实现类不同也相等）
```

`retainAll` / `removeAll` 都是**原地修改调用者**，不返回新列表，所以上面都先 `new ArrayList<>(a)` 拷了一份。

关于 `List.equals`：**只看元素内容和顺序，不看实现类**。

```java
List.of("A").equals(new ArrayList<>(List.of("A")))   // true
List.of("A", "B").equals(List.of("B", "A"))          // false，顺序不同
```

### 遍历的五种方式

| 方式 | 什么时候用 |
|------|-----------|
| 普通 `for` | 需要下标参与逻辑时 |
| 增强 `for` | **默认用这个**，最简洁 |
| `Iterator` | 要在遍历中删除元素时 |
| `ListIterator` | 要双向遍历，或遍历中 `set` / `add` |
| `forEach` + Lambda | 函数式风格，单行操作 |

```
1 普通 for（有下标）  : 0->A 1->B 2->C
2 增强 for（最常用）  : A B C
3 Iterator（可删除）  : A B C
4 ListIterator 倒序  : C B A
5 forEach（函数式）  : A B C
```

增强 `for` 编译后就是 `Iterator`，两者等价：

```java
for (String s : list) { ... }
// 编译器展开成：
for (Iterator<String> it = list.iterator(); it.hasNext(); ) {
    String s = it.next();
    ...
}
```

知道这一点，第 8 节的 `ConcurrentModificationException` 就好理解了。

### JDK 21 新增的方法

JDK 21 给 List 加了 `SequencedCollection` 接口，三个实用方法：

```
getFirst()        : A（以前要写 get(0)）
getLast()         : C（以前要写 get(size()-1)）
reversed()        : [C, B, A]（反转视图，不拷贝）
```

还有 `addFirst` / `addLast` / `removeFirst` / `removeLast`。

注意 `reversed()` 返回的是**视图**，和 `Collections.reverse()`（原地反转）不是一回事：

```java
List<Integer> list = new ArrayList<>(List.of(1, 2, 3));
List<Integer> view = list.reversed();     // [3, 2, 1]，原列表没变
Collections.reverse(list);                // 原列表变成 [3, 2, 1]
```

空列表上 `getFirst()` 抛 `NoSuchElementException`，不是返回 `null`。

---

# 第二部分：三个实现类

## 4. ArrayList：动态数组

> 配套代码：[`s02_impl/ArrayListGrowthDemo.java`](demo/list/s02_impl/ArrayListGrowthDemo.java)

### 底层就是一个 Object[]

```java
public class ArrayList<E> extends AbstractList<E> implements List<E>, RandomAccess, Cloneable {
    transient Object[] elementData;   // 真正存数据的数组
    private int size;                 // 实际元素个数，不等于 elementData.length
}
```

记住两个概念的区别：

- **size**：实际放了多少个元素，就是 `size()` 返回的值
- **capacity**：底层数组的长度 `elementData.length`，外部看不到

比如一个刚 `add` 了 3 个元素的新 `ArrayList`，size 是 3，capacity 是 10 —— 有 7 个位置是空着备用的。

### 扩容机制实测

用反射读 `elementData.length`，看真实的容量变化：

```
new ArrayList<>() 初始容量 = 0（懒加载，还没分配数组）
添加第  1 个元素时扩容： 0 -> 10
添加第 11 个元素时扩容：10 -> 15
添加第 16 个元素时扩容：15 -> 22
添加第 23 个元素时扩容：22 -> 33
添加第 34 个元素时扩容：33 -> 49
最终 size = 40，capacity = 49
```

两个要点：

**1. `new ArrayList<>()` 的初始容量是 0，不是 10。**

```java
// JDK 源码
private static final Object[] DEFAULTCAPACITY_EMPTY_ELEMENTDATA = {};

public ArrayList() {
    this.elementData = DEFAULTCAPACITY_EMPTY_ELEMENTDATA;   // 长度 0 的共享空数组
}
```

直到第一次 `add` 才分配长度 10 的数组。这叫懒加载 —— 很多 List 创建后从来没放过东西，
提前分配 10 个槽位是浪费。

**2. 之后每次扩容到原来的 1.5 倍。**

```java
int newCapacity = oldCapacity + (oldCapacity >> 1);
```

`>> 1` 是右移一位，等价于除以 2（向下取整）。所以：

```
  10 + (10 >> 1) = 10 +  5 = 15
  15 + (15 >> 1) = 15 +  7 = 22
  22 + (22 >> 1) = 22 + 11 = 33
  33 + (33 >> 1) = 33 + 16 = 49
  49 + (49 >> 1) = 49 + 24 = 73
```

容量序列：`0 → 10 → 15 → 22 → 33 → 49 → 73 → 109 → 163 → 244 → ...`

**为什么是 1.5 倍而不是 2 倍？** 这是空间和时间的折中。2 倍（`Vector` 的做法）扩容次数更少，
但容易浪费内存 —— 一个有 1001 个元素的列表，2 倍策略下容量会是 2000，近一半空着。
1.5 倍的浪费更小，扩容次数也不会多太多。

### 扩容的代价

```java
elementData = Arrays.copyOf(elementData, newCapacity);
```

`Arrays.copyOf` 要新建数组 + 整体拷贝，是 O(n) 操作。

但因为容量是**指数增长**的，n 次 `add` 的总拷贝量是 `10 + 15 + 22 + ... ≈ 3n`，
平摊到每次 `add` 上是常数。所以 `add` 的时间复杂度写作 **O(1) 均摊**。

### 构造时传容量能省多少

实测 300 万个元素：

```
new ArrayList<>()      :  135 ms（扩容约 32 次）
new ArrayList<>(3000000):   67 ms（0 次扩容）
```

快一倍。所以：

```java
// 知道大概多少个元素时，构造时就传进去
List<Order> orders = new ArrayList<>(rows.size());
for (Row row : rows) {
    orders.add(convert(row));
}
```

这是一个零成本的优化习惯，尤其是在循环里构建列表时。

### 两个只有 ArrayList 才有的方法

```java
ArrayList<Integer> list = new ArrayList<>();
list.ensureCapacity(1000);    // 提前扩到 1000，避免中途反复扩容
list.trimToSize();            // 把容量削到 size，释放多余内存
```

实测：

```
ensureCapacity(1000) 后放 10 个元素，capacity = 1000，size = 10
trimToSize() 后      capacity = 10，size = 10
```

`trimToSize()` 的使用场景：一个长期驻留内存的大列表，构建完成后不再增长，
调一下能把预留空间还给堆。日常开发很少需要。

注意这两个方法在 `List` 接口上没有，变量得声明成 `ArrayList`。

### 为什么随机访问快

```java
public E get(int index) {
    Objects.checkIndex(index, size);
    return elementData[index];     // 一步到位
}
```

数组元素在内存里连续排列，第 i 个元素的地址 = 首地址 + i × 元素大小，一次乘法加法就算出来了。
这是 O(1)，而且因为连续，CPU 缓存命中率高，实际常数也很小。

`ArrayList implements RandomAccess` 这个标记接口就是在声明"我支持高效随机访问"，
`Collections.binarySearch` 等算法会据此选择不同的实现路径（第 15 节会看到差别）。

---

## 5. LinkedList：双向链表

> 配套代码：[`s02_impl/LinkedListDemo.java`](demo/list/s02_impl/LinkedListDemo.java)

### 结构

```
  null <- [A] <-> [B] <-> [C] -> null
          ^first          ^last
```

每个元素是一个 `Node`，装着 `prev`、`item`、`next` 三个字段。
`LinkedList` 对象本身只持有 `first` 和 `last` 两个指针，没有数组，所以**永不扩容**。

代价是内存：一个元素除了值本身，还要存两个引用和一个对象头。
单元素内存开销是 `ArrayList` 的好几倍。

### get(i) 是 O(n)，后果很严重

实测 10 万个元素，用下标 `for` 循环遍历：

```
  ArrayList  :     2 ms
  LinkedList :  6147 ms  （慢 2655 倍）
```

慢 2655 倍。原因是每次 `get(i)` 都要从头（或尾）一个个走过去，
整个循环的复杂度从 O(n) 退化成 **O(n²)**。

换成增强 `for`：

```
  LinkedList 用增强 for :     3 ms
```

从 6147 ms 降到 3 ms。**遍历 `LinkedList` 必须用增强 for / Iterator，绝不能用下标 for。**

> 小优化：`LinkedList.get(i)` 会先判断 i 在前半段还是后半段，从近的那一端出发，
> 所以最坏走 n/2 步。但仍然是 O(n)。

### "中间插入快"的真相

这是关于 `LinkedList` 流传最广的说法，也是最容易误导人的一句。

**场景 A：用 `add(size()/2, e)` 在中间插 2 万次**

```
  ArrayList  :    51 ms（System.arraycopy 是 native 的块内存移动，极快）
  LinkedList :  1351 ms（光是走到中间就要 n/2 次指针跳转）
```

`ArrayList` 快 26 倍，和"常识"完全相反。

**场景 B：先 `listIterator(n/2)` 定位好，再连续 `add` 2 万次**

```
  ArrayList  :    42 ms
  LinkedList :     1 ms
```

这次 `LinkedList` 快 42 倍。

**差别在哪？** `LinkedList` 的插入操作本身确实是 O(1)（只改几个指针），
但**定位到插入点是 O(n)**。两步加起来还是 O(n)。

而 `ArrayList` 定位是 O(1)，搬移是 O(n) —— 但搬移走的是 `System.arraycopy`，
这是一条编译成 CPU 块内存复制指令的 native 方法，常数极小。
"移动 5 万个连续的引用"比"跳转 2.5 万次指针"反而更快。

**所以那句话完整的说法应该是：** LinkedList 的插入删除快，前提是你已经持有那个位置的迭代器。
只要还需要按下标定位，优势就被定位的 O(n) 吃掉了。

### LinkedList 也是 Queue 和 Deque

```java
public class LinkedList<E> extends AbstractSequentialList<E>
        implements List<E>, Deque<E>, Cloneable, Serializable
```

所以它能当队列和栈用：

```java
Queue<String> queue = new LinkedList<>();
queue.offer("任务1");                // 入队
queue.poll();                        // 出队

Deque<String> stack = new LinkedList<>();
stack.push("第1层");                 // 压栈（插到头部）
stack.pop();                         // 弹栈
```

**两套 API 在空列表上的行为不同**，这点要注意：

```
  peek()        -> null（Queue 风格：返回 null）
  poll()        -> null（Queue 风格：返回 null）
  getFirst()    -> NoSuchElementException（List 风格：抛异常）
  element()     -> NoSuchElementException（Queue 风格的抛异常版）
```

| 操作 | 返回 null 的版本 | 抛异常的版本 |
|------|-----------------|-------------|
| 看头部 | `peek()` | `element()` / `getFirst()` |
| 取头部 | `poll()` | `remove()` / `removeFirst()` |
| 加尾部 | `offer(e)` | `add(e)` / `addLast(e)` |

### 队列场景优先 ArrayDeque

实测 200 万次入队 + 200 万次出队：

```
  ArrayDeque :   71 ms（循环数组，无节点对象，缓存友好）
  LinkedList :  372 ms（每个元素都要 new 一个 Node）
```

`ArrayDeque` 快 5 倍。JDK 文档里对 `Stack` 和 `LinkedList` 当栈用都不推荐，官方建议 `ArrayDeque`。

### 结论：LinkedList 现在基本不用

| 需求 | 用什么 |
|------|-------|
| 普通列表 | `ArrayList` |
| 队列 / 栈 / 双端队列 | `ArrayDeque` |
| 阻塞队列 | `ArrayBlockingQueue` / `LinkedBlockingQueue` |
| 真的需要"持有迭代器反复在中间插删" | `LinkedList`（极少见） |

`LinkedList` 现在的主要价值是教学 —— 它是理解链表结构最直观的例子。
真实项目里见到 `new LinkedList<>()` 当 List 用，基本都是误用。

---

## 6. Vector 与 Stack：为什么不用了

> 配套代码：[`s02_impl/VectorStackDemo.java`](demo/list/s02_impl/VectorStackDemo.java)

`Vector` 比 `ArrayList` 还老（JDK 1.0 就有），用法几乎一样：

```java
Vector<String> v = new Vector<>();
v.add("A");
v.addElement("B");       // Vector 独有的老式方法名
v.elementAt(0);          // 等价于 get(0)
```

和 `ArrayList` 的三处差别：

| | `ArrayList` | `Vector` |
|---|---|---|
| 扩容倍数 | 1.5 倍 | 2 倍 |
| 线程安全 | 否 | 每个方法都带 `synchronized` |
| 默认容量 | 懒加载，首次 add 才分配 | 构造时就分配 10 个 |

### 理由一：单线程下加锁是纯损耗

实测 2000 万次 `add`：

```
ArrayList :  501 ms
Vector    :  586 ms
```

差距不算夸张（JIT 的锁消除帮了忙），但这是白花的钱 —— 绝大多数 List 根本不会被多线程访问。

### 理由二（关键）：方法级加锁挡不住组合操作

这才是 `Vector` 被淘汰的真正原因。看这段代码：

```java
if (!v.contains(x)) {
    v.add(x);
}
```

`contains` 和 `add` 各自都加了锁，但**两次加锁之间锁是释放的**。
线程 A 查完发现不存在、还没来得及 add 时，线程 B 也查了一遍，也发现不存在 —— 两个都 add 了。

实测 20 个线程并发执行上面这段：

```
第 1 次：期望 200 个不重复元素，实际 size = 213，去重后 = 200  <- 出现重复
第 2 次：期望 200 个不重复元素，实际 size = 205，去重后 = 200  <- 出现重复
第 3 次：期望 200 个不重复元素，实际 size = 208，去重后 = 200  <- 出现重复
```

要修正，还得自己 `synchronized` 包住整段 —— 那 `Vector` 的方法锁就纯属多余开销了。

**"每个方法都加锁"给人一种虚假的安全感**，但它只保证单个方法原子，不保证业务逻辑原子。
而业务逻辑几乎总是由多个方法调用组成的。

### 理由三：Stack 的遍历顺序是反的

`Stack extends Vector`，这个继承关系带来一个实打实的坑：

```
直接打印      : [第1个进, 第2个进, 第3个进]   <- 看起来是「先进的在前」
增强 for 遍历 : 第1个进 第2个进 第3个进   <- 从栈底到栈顶
实际弹栈顺序  : 第3个进 第2个进 第1个进   <- 从栈顶到栈底，和遍历正好相反
```

**遍历顺序和弹栈顺序相反。** 因为 `push` 实际是往底层数组尾部 `add`，而遍历是从下标 0 开始。

写出"遍历栈来处理元素"的代码，顺序就是错的，而且**不报错**。

对比 `ArrayDeque`：

```
直接打印      : [第3个进, 第2个进, 第1个进]
增强 for 遍历 : 第3个进 第2个进 第1个进   <- 栈顶在前，符合直觉
```

### 替换对照表

| 旧写法 | 换成 |
|--------|------|
| `new Vector<>()` | `new ArrayList<>()` |
| 需要同步的 List | `Collections.synchronizedList(...)` 或 `CopyOnWriteArrayList` |
| `new Stack<>()` | `new ArrayDeque<>()` |
| 需要同步的栈/队列 | `ConcurrentLinkedDeque` / `LinkedBlockingDeque` |

`Vector` 和 `Stack` 没有被标记 `@Deprecated`，老代码还能跑。但 JDK 文档里明确建议用新类替代，
新代码里不要再出现它们。

---

## 7. 性能横评与选型

> 配套代码：[`s02_impl/PerformanceDemo.java`](demo/list/s02_impl/PerformanceDemo.java)

### ArrayList / LinkedList / Vector

实测结果（每行三种实现用的是同一个 n，可以横向比；不同行的 n 不同，不要纵向比）：

```
操作                             ArrayList  LinkedList      Vector
------------------------------------------------------------------
尾部添加 add(e)   n=20万           4448 μs     1371 μs     8212 μs
头部添加 add(0,e) n=2万              17 ms     1217 μs       14 ms
下标读取 get(i)   n=2万             695 μs      163 ms      872 μs
增强 for 遍历     n=20万            516 μs     1218 μs     3610 μs
中间插入 add(n/2) n=1万            5007 μs      146 ms     4828 μs
contains ×2000次  n=1万              14 ms       45 ms       15 ms
```

读这张表的方式：

- **下标读取**：`LinkedList` 慢 234 倍。这是它最致命的短板
- **头部添加**：`LinkedList` 快 14 倍。这是它唯一明显的优势，但 `ArrayDeque` 更快
- **中间插入**：`LinkedList` 慢 29 倍，和"常识"相反（原因见第 5 节）
- **遍历**：`LinkedList` 慢 2 倍多。虽然都是 O(n)，但数组的内存连续，CPU 缓存命中率高
- **尾部添加**：`LinkedList` 这次略快，因为 `ArrayList` 中间要扩容拷贝

### 时间复杂度对照

| 操作 | ArrayList | LinkedList | 为什么 |
|------|-----------|------------|--------|
| `get(i)` / `set(i)` | O(1) | O(n) | 数组按偏移算地址，链表要走指针 |
| `add(e)` 尾部 | O(1) 均摊 | O(1) | ArrayList 偶尔触发扩容拷贝 |
| `add(0, e)` 头部 | O(n) | O(1) | 数组要把全部元素右移一格 |
| `add(i, e)` 中间 | O(n) | O(n) | 链表的 O(n) 花在"走到 i"上 |
| `remove(i)` | O(n) | O(n) | 同上 |
| `contains` / `indexOf` | O(n) | O(n) | 都要逐个 `equals` |
| 遍历 | O(n) | O(n) | 数组常数小得多 |

**注意最后两行**：复杂度相同不等于性能相同。常数因子差几倍到几十倍是常事。
复杂度只告诉你"数据量变大时增长得多快"，不告诉你"现在哪个更快"。

### CopyOnWriteArrayList：读极快，写极慢

实测：

```
20000 次尾部 add：
  ArrayList            :     443 μs
  CopyOnWriteArrayList :     115 ms   <- 慢约 261 倍

100000 次 get(i)：
  ArrayList            :     711 μs
  CopyOnWriteArrayList :     887 μs   <- 读基本没有差距
```

它的实现是**写时复制**：

```java
public boolean add(E e) {
    synchronized (lock) {
        Object[] es = getArray();
        int len = es.length;
        es = Arrays.copyOf(es, len + 1);   // 整个数组复制一份
        es[len] = e;
        setArray(es);                      // 换引用，array 字段是 volatile
        return true;
    }
}
```

每次写都把**整个数组**复制一遍，所以单次 `add` 是 O(n)，n 次 `add` 累计 O(n²)。
读则是直接读 `volatile` 数组引用，完全不加锁。

**适用判断**：写次数远小于读次数。典型场景：

- 监听器 / 回调列表：启动时注册一次，之后每次事件都要遍历
- 配置、白名单：偶尔刷新，持续被读

**不适用**：任何持续写入的场景，尤其不要用它收集并发任务的结果。

> 构造时传入已有集合（`new CopyOnWriteArrayList<>(seed)`）或用 `addAll` 批量装入，
> 只拷贝一次数组，比循环逐个 `add` 快几个数量级。

### 频繁 contains 说明你要的是 Set

实测在 10 万个元素里查最后一个，重复 2 万次：

```
  ArrayList.contains :    1290 ms   （O(n)，每次要比最多 100000 次 equals）
  HashSet.contains   :     266 μs   （O(1)，算一次 hash）
  相差约 4841 倍
```

**这个差距换数据结构才能解决，优化循环写法没用。**

如果既要保持顺序又要快速查找：

- `LinkedHashSet` —— 保持插入顺序 + O(1) 查找，但不能有重复元素、没有下标
- `List` + `HashSet` 双结构 —— List 管顺序，Set 管查找，代价是要同时维护两份

### 选型决策树

```
需要存一组数据？
├─ 需要下标访问 / 需要保留重复 / 需要保留顺序
│   └─ 需要线程安全？
│       ├─ 不需要（95% 的情况）         -> ArrayList
│       ├─ 读极多写极少                 -> CopyOnWriteArrayList
│       └─ 读写都多                     -> ArrayList + 自己加锁
├─ 只在两端操作（队列 / 栈）            -> ArrayDeque
├─ 需要去重                             -> HashSet / LinkedHashSet
├─ 需要按 key 查找                      -> HashMap
└─ 需要自动排序                         -> TreeSet / TreeMap
```

四条实用结论：

1. **默认用 `ArrayList`。** 最常见的两个操作（尾部添加、下标读取）它都最快
2. **`LinkedList` 的理论优势在实测里几乎兑现不了。** 需要两端操作就用 `ArrayDeque`
3. **频繁 `contains` 就换 `Set`。** 这是数据结构问题，不是代码优化问题
4. **知道大概元素数量时，构造时传容量**：`new ArrayList<>(1000)`

### 关于上面所有数字的免责声明

**这些毫秒数只用于说明量级差异，不要当成固定值。** 换机器、换 JDK 版本、
后台有别的进程在跑，数字都会变。本文的测量也不是严谨的 JMH 基准（JIT 预热做了简化、没隔离 GC）。

**稳定的是方向**：`LinkedList.get(i)` 一定远慢于 `ArrayList.get(i)`，
`HashSet.contains` 一定远快于 `List.contains`，`CopyOnWriteArrayList` 的写一定远慢于读。

---

# 第三部分：六个必踩的坑

这一部分是本文的重点。前面的内容读完能让你**会用** List，
这一部分的内容决定你**会不会写出线上 bug**。

## 8. 坑一：遍历中删除元素

> 配套代码：[`s03_traps/IterationRemoveDemo.java`](demo/list/s03_traps/IterationRemoveDemo.java)

这是 List 相关事故里最高频的一类。

### 现象一：抛 ConcurrentModificationException

```java
List<String> list = new ArrayList<>(List.of("A", "B", "删", "C", "D"));
for (String s : list) {
    if ("删".equals(s)) {
        list.remove(s);       // 炸
    }
}
```

```
结果：抛 ConcurrentModificationException
```

**注意异常名里有 `Concurrent`，但这是单线程代码。** 它的真正含义是
"集合在迭代期间被结构性修改了"，和多线程没有必然关系。

### 现象二（更危险）：不抛异常，但漏删

```java
List<String> a = new ArrayList<>(List.of("A", "B", "删", "删"));
for (String s : a) {
    if ("删".equals(s)) {
        a.remove(s);
    }
}
```

```
结果：[A, B, 删]   <- 没抛异常，但只删掉一个！还剩一个没删
```

下标 `for` 正序删除也一样：

```java
List<String> b = new ArrayList<>(List.of("删", "删", "A", "删", "删"));
for (int i = 0; i < b.size(); i++) {
    if ("删".equals(b.get(i))) {
        b.remove(i);          // 删完后面元素左移，i++ 跳过了一个
    }
}
```

```
结果：[删, A, 删]   <- 相邻的重复元素被跳过了，不报错
```

**这两种才是真正要命的。** 抛异常至少立刻暴露问题；静默漏删会一路带着错误数据跑下去，
而且测试数据凑巧的话，功能看起来完全正常。

### 原理：modCount 与 expectedModCount

`ArrayList` 内部有个字段 `modCount`，记录"结构被修改过多少次"。
`add` / `remove` / `clear` 都会让它 +1，`set` 不会（不改变结构）。

创建迭代器时，迭代器把当前 `modCount` 抄一份存为 `expectedModCount`。
之后每次 `next()` 都先检查：

```java
final void checkForComodification() {
    if (modCount != expectedModCount)
        throw new ConcurrentModificationException();
}
```

直接调 `list.remove()` 只改 `modCount`，不改迭代器的 `expectedModCount`，两个数一对不上就抛异常。

**那为什么删倒数第二个不抛？** 看 `hasNext` 的实现：

```java
public boolean hasNext() {
    return cursor != size;      // 注意：是 !=，不是 <
}
```

走查 `[A, B, 删, 删]`：

```
next() 返回 "删"（下标 2）后，cursor = 3，size = 4
remove 之后 size 变成 3，列表是 [A, B, 删]
hasNext() 判断 cursor(3) != size(3) -> false，循环直接结束
-> 从没执行 next()，checkForComodification 根本没机会跑
```

**"漏删"和"抛异常"是同一个 bug 的两种表现**，取决于被删元素的位置。
这也说明：`ConcurrentModificationException` 是一个"尽力而为"的检测机制，
JDK 文档里明确说它**不保证**一定能检测到。

### 五种正确写法

```java
// 1. removeIf —— 首选，一行搞定
list.removeIf(s -> "删".equals(s));

// 2. Iterator.remove —— 删除时还要做别的事
Iterator<String> it = list.iterator();
while (it.hasNext()) {
    if ("删".equals(it.next())) {
        it.remove();              // 它会同步更新 expectedModCount
    }
}

// 3. 倒序下标循环 —— 需要下标参与判断
for (int i = list.size() - 1; i >= 0; i--) {
    if ("删".equals(list.get(i))) {
        list.remove(i);           // 删除后不影响未遍历部分（前面）的下标
    }
}

// 4. Stream 过滤生成新列表 —— 不想动原列表
List<String> result = list.stream()
        .filter(s -> !"删".equals(s))
        .collect(Collectors.toList());

// 5. ListIterator —— 遍历中既要删又要改
ListIterator<String> lit = list.listIterator();
while (lit.hasNext()) {
    String s = lit.next();
    if ("删".equals(s)) {
        lit.remove();
    } else {
        lit.set(s.toLowerCase());
    }
}
```

实测结果（原始都是 `[A, B, 删, C, D]`，第 3 种用 `[删, 删, A, 删, 删]`）：

```
1 removeIf（JDK 8+，首选）     : [A, B, C, D]
2 Iterator.remove()           : [A, B, C, D]
3 倒序下标 for                 : [A]（原始 [删,删,A,删,删]，全删对了）
4 Stream.filter 生成新列表     : [A, B, C, D]，原列表没动：[A, B, 删, C, D]
5 ListIterator（可删可改）     : [a, b, c, d]
```

怎么选：

| 情况 | 用哪个 |
|------|-------|
| 只是按条件删 | `removeIf` |
| 删的同时要做别的事（记日志、发消息） | `Iterator` / `ListIterator` |
| 不想动原列表 | `Stream.filter` |
| 需要下标参与判断 | 倒序 `for` |

### 遍历中 add 也会炸，set 不会

```
遍历中 add -> ConcurrentModificationException

但 set 不会，因为 set 不改变结构，modCount 不变：
下标 for 里 set        -> [A!, B!, C!]（安全）
replaceAll             -> [A!, B!, C!]（更推荐）
```

**一句话：遍历中改【值】可以，改【结构】（增删）不行。**

### CopyOnWriteArrayList 不抛 CME，但有别的问题

```
原始：[A, B, 删, C]
遍历中删除后：[A, B, C]   <- 删成功了，没抛异常
```

因为它的迭代器拿的是一份**数组快照**，原列表怎么改都和快照无关。

但快照意味着看不到新数据：

```
列表现在是 [A, B, C]，而迭代器只遍历到：A B
并且 Iterator.remove() 直接不支持：UnsupportedOperationException
```

所以 `CopyOnWriteArrayList` 不是"遍历中能安全删除"，而是"遍历的是旧数据"。
用它解决 CME 相当于换了个问题。

---

## 9. 坑二：Arrays.asList

> 配套代码：[`s03_traps/ArraysAsListDemo.java`](demo/list/s03_traps/ArraysAsListDemo.java)

`Arrays.asList()` 太常用，坑也太常踩。核心认知：
**它返回的不是 `java.util.ArrayList`，而是 `Arrays` 的一个内部类，一个"套在数组外面的壳"。**

### 坑 1：返回类型不是 java.util.ArrayList

```
实际类型：java.util.Arrays$ArrayList
```

名字也叫 `ArrayList`，但是 `Arrays` 的私有静态内部类，和 `java.util.ArrayList` 毫无关系。所以：

```java
ArrayList<String> l = (ArrayList<String>) Arrays.asList("A");
```

能通过编译，运行时必炸：

```
ClassCastException: class java.util.Arrays$ArrayList cannot be cast to class java.util.ArrayList
```

### 坑 2：长度固定，不能 add / remove

```
列表：[A, B, C]
add("D")    -> UnsupportedOperationException
remove(0)   -> UnsupportedOperationException
clear()     -> UnsupportedOperationException
set(0, ...)  -> 成功：[改过了, B, C]   <- 注意 set 是允许的！
```

原因：`Arrays$ArrayList` 继承 `AbstractList`，只实现了 `get` / `set` / `size`，
没实现 `add` / `remove`。父类的默认实现就是抛 `UnsupportedOperationException`。

**因为底层是一个定长数组，长度根本改不了，但每个位置的值可以改。**

和 `List.of()` 的关键区别：

| | `add` / `remove` | `set` |
|---|---|---|
| `Arrays.asList(...)` | 抛异常 | **可以** |
| `List.of(...)` | 抛异常 | 抛异常 |

这个区别有实际影响：`Arrays.asList(3, 1, 2).sort(null)` 能成功（排序只是反复 `set`），
而 `List.of(3, 1, 2).sort(null)` 抛异常。

### 坑 3：和原数组是同一份数据

```java
String[] arr = {"A", "B", "C"};
List<String> list = Arrays.asList(arr);
```

实测双向联动：

```
改列表 list.set(0, "改列表")：
  列表 -> [改列表, B, C]
  数组 -> [改列表, B, C]   <- 数组也变了

改数组 arr[2] = "改数组"：
  数组 -> [改列表, B, 改数组]
  列表 -> [改列表, B, 改数组]   <- 列表也变了
```

`Arrays.asList` 没有拷贝数据，只是把数组引用存了起来。
**把这种列表传给别的方法，对方改了值，你的数组会跟着变** —— 很难查的 bug。

要真拷贝，包一层：

```java
List<String> copy = new ArrayList<>(Arrays.asList(arr));
```

```
  列表 -> [只改列表, Y]，数组 -> [X, Y]   <- 数组没变，是真拷贝
```

### 坑 4：传 int[] 进去，得到 size=1 的列表

```java
int[] nums = {1, 2, 3};
List<int[]> wrong = Arrays.asList(nums);
```

```
Arrays.asList(nums).size() = 1   <- 期望 3，实际 1
元素类型：int[]，内容 [1, 2, 3]
```

原因：`asList` 的签名是 `asList(T... a)`，`T` 必须是引用类型。
`int[]` 本身是一个对象，所以被当成"一个元素"塞进去了。

```
换成 Integer[]：size = 3，内容 [1, 2, 3]   <- 正确
```

`int[]` 转 `List<Integer>` 的正确写法：

```java
Arrays.stream(nums).boxed().collect(Collectors.toList());   // 可变
Arrays.stream(nums).boxed().toList();                       // 不可变，JDK 16+
```

### 想要一个可变 List，用这些

```java
new ArrayList<>(Arrays.asList(arr))                                  // 从数组来
new ArrayList<>(List.of("A", "B", "C"))                              // 直接写字面量，JDK 9+
Arrays.stream(arr).collect(Collectors.toCollection(ArrayList::new))  // Stream 链路里
```

### 什么时候可以放心用 Arrays.asList

三个条件同时满足：**只读、临时、不往外传**。

```java
// 当只读的常量
List<String> allowed = Arrays.asList("admin", "root", "ops");
if (allowed.contains(role)) { ... }

// 配合 addAll 批量添加
target.addAll(Arrays.asList("A", "B", "C"));
```

不过 JDK 9 之后这些场景用 `List.of` 更好：语义更明确（真不可变）、不和数组联动、
`null` 会直接报错而不是悄悄存进去。

```
Arrays.asList("A", null) -> [A, null]（允许 null）
List.of("A", null)       -> NullPointerException（不允许 null）
```

---

## 10. 坑三：不可变 ≠ 不可修改视图

> 配套代码：[`s03_traps/ImmutableListDemo.java`](demo/list/s03_traps/ImmutableListDemo.java)

这两个词经常被混用，但它们是两回事：

- **不可变（immutable）**：数据本身没人能改
- **不可修改视图（unmodifiable view）**：只是你手上这个引用改不了，底层集合变了它照样跟着变

### List.of()：真正不可变

```
List.of("A", "B", "C")
  add     -> UnsupportedOperationException
  remove  -> UnsupportedOperationException
  set     -> UnsupportedOperationException
  clear   -> UnsupportedOperationException
  sort    -> UnsupportedOperationException
  removeIf -> UnsupportedOperationException
```

三个特性：

**a) 不允许 `null` 元素**

```
List.of("A", null) -> NullPointerException
```

连 `contains(null)` 都会抛异常，这点容易踩：

```
List.of("A").contains(null) -> NullPointerException
（ArrayList 的 contains(null) 是正常返回 false 的）
new ArrayList<>().contains(null) -> false
```

**b) 不保留对任何外部对象的引用**，没有联动风险。

**c) 内部实现针对小列表做了优化**

```
List.of()      -> ListN
List.of(1)     -> List12
List.of(1,2)   -> List12
List.of(1,2,3) -> ListN
```

`List12` 直接用两个字段存元素，连数组都不建。另外 `of` 方法对 0~10 个参数各有一个固定参数的重载，
11 个以上才走 `of(E...)` 可变参数，省掉一次数组分配。

### Collections.unmodifiableList()：只是一层壳

```java
List<String> origin = new ArrayList<>(List.of("A", "B", "C"));
List<String> view = Collections.unmodifiableList(origin);

view.add("X");           // UnsupportedOperationException
origin.add("偷偷加的");   // 但这个可以
```

实测：

```
对原列表 origin.add("偷偷加的") 之后：
  原列表 -> [A, B, C, 偷偷加的]
  视图   -> [A, B, C, 偷偷加的]   <- 视图也变了！
```

**所以把它当"不可变快照"返回给调用方是不安全的。** 只要你自己还持有原列表的引用，
数据随时可能变。

更糟的是，遍历视图时改原列表，照样抛 CME：

```
遍历视图时 origin.add(...) -> ConcurrentModificationException
```

### 正确的防御性返回

```java
// 两种都可以，第一种更简洁
return List.copyOf(internalList);
return Collections.unmodifiableList(new ArrayList<>(internalList));
```

关键是**先拷贝，再包不可变**。单独用 `unmodifiableList` 是不够的。

### List.copyOf()：拷贝 + 不可变

```
原列表加了 C -> [A, B, C]
copyOf 结果  -> [A, B]   <- 没被影响，它是真拷贝
copy.add -> UnsupportedOperationException
```

一个优化细节：源本身已经不可变时，`copyOf` 直接返回原对象，不做拷贝。

```
List.copyOf(List.of(...)) == 原对象 ? true
```

这是安全的，因为不可变对象共享没有风险。

### Stream 的三种收集方式

```
collect(Collectors.toList())  -> 类型 ArrayList，可变
stream().toList()             -> 类型 ListN，不可变（JDK 16+）
collect(toUnmodifiableList()) -> 类型 ListN，不可变（JDK 10+）
```

**`Collectors.toList()` 的文档只承诺"返回一个 List"**，没承诺可变、也没承诺是 `ArrayList`。
当前实现返回 `ArrayList`，但不要依赖这一点。

要明确可变就显式指定容器：

```java
.collect(Collectors.toCollection(ArrayList::new))
```

一个容易忽略的差别：

```
Stream.of("A", null).toList()                   -> [A, null]（允许 null）
collect(toUnmodifiableList()) 遇到 null         -> NullPointerException
```

### 空列表与单元素列表

```
List.of()                 -> []，类型 ListN
Collections.emptyList()   -> []，类型 EmptyList
emptyList() 每次返回同一个单例对象：true
```

**实用建议：方法返回空结果时返回 `List.of()`，不要返回 `null`。**

```java
List<Order> findOrders(long userId) {
    if (noResult) {
        return List.of();      // 不要 return null
    }
    ...
}
```

调用方就不必写 `if (result != null)` 了，直接遍历，循环体执行 0 次：

```
遍历 noResult() 的次数：0（没有 NPE 风险）
```

这条习惯能消掉相当一部分 NPE。

### 重要：不可变只保证"列表结构"，不保证"元素内容"

```java
StringBuilder sb1 = new StringBuilder("可变对象A");
List<StringBuilder> list = List.of(sb1, sb2);
sb1.append("-被改了");
```

```
List.of(sb1, sb2) -> [可变对象A, 可变对象B]
执行 sb1.append("-被改了") 之后：
  [可变对象A-被改了, 可变对象B]   <- 列表内容变了，而且完全合法
```

`List.of` **保证**的是：不能增删元素、不能把某个位置换成另一个对象。
它**不保证**的是：元素对象自己不被修改。

要做到真正的深层不可变，元素类型本身也必须不可变 —— 用 `String`、`Integer`、`record`、
或者所有字段都 `final` 且不暴露可变引用的类。

```java
record Point(int x, int y) { }
List<Point> points = List.of(new Point(1, 2), new Point(3, 4));   // 这才是真正不可变
```

### 为什么要用不可变 List

1. **线程安全**：不可变对象天然可以被多线程共享，不需要任何锁
2. **防御性返回**：别人拿到你的内部列表也改不了，封装不会被破坏
3. **可以安全做 Map 的 key**（前提是元素也不可变）
4. **意图明确**：读代码的人立刻知道这个列表不会变
5. **更省内存**：`List.of` 没有预留容量，不像 `ArrayList` 要留扩容空间

反面示例 —— 暴露内部可变列表：

```java
class Service {
    private final List<String> items = new ArrayList<>(List.of("A", "B"));

    List<String> getItems() {
        return items;              // 直接把内部引用交出去
    }
}

service.getItems().clear();        // 外部一句话清空你的内部状态
```

```
外部调用 getItems().clear() 后，内部变成 []
改成 List.copyOf 后，外部 clear() -> UnsupportedOperationException，内部仍是 [A, B]
```

### 八种写法速查

| 写法 | add/remove | set | 拷贝数据 | 允许 null |
|------|-----------|-----|---------|----------|
| `new ArrayList<>()` | 可以 | 可以 | - | 可以 |
| `Arrays.asList(...)` | 抛异常 | **可以** | 不拷贝 | 可以 |
| `List.of(...)` | 抛异常 | 抛异常 | 拷贝 | 不可以 |
| `List.copyOf(src)` | 抛异常 | 抛异常 | 拷贝 | 不可以 |
| `Collections.unmodifiableList(src)` | 抛异常 | 抛异常 | **不拷贝** | 看源列表 |
| `stream().toList()` | 抛异常 | 抛异常 | 拷贝 | 可以 |
| `collect(Collectors.toList())` | 当前可以 | 可以 | 拷贝 | 可以 |
| `collect(toUnmodifiableList())` | 抛异常 | 抛异常 | 拷贝 | 不可以 |

默认选择：

- 要可变 → `new ArrayList<>()`
- 要常量 → `List.of()`
- 对外返回快照 → `List.copyOf()`

---

## 11. 坑四：subList 是视图

> 配套代码：[`s03_traps/SubListDemo.java`](demo/list/s03_traps/SubListDemo.java)

`subList(from, to)` 看起来是"取一段出来"，实际拿到的是一个**指向原列表的窗口**，双向联动。

### 基础规则

```
列表          : [A, B, C, D, E]
subList(1, 4)  : [B, C, D]   <- 左闭右开，含下标 1,2,3
subList(0, 0)  : []   <- 空列表，合法
subList(5, 5)  : []   <- from == size 也合法
subList(3, 1)  : IllegalArgumentException -> fromIndex(3) > toIndex(1)
subList(0, 99) : IndexOutOfBoundsException
```

### 改子列表，原列表跟着变

```
原列表 : [A, B, C, D, E]
子列表 : [B, C, D]

sub.set(0, "改了")：
  子列表 -> [改了, C, D]
  原列表 -> [A, 改了, C, D, E]   <- 下标 1 被改了

sub.add("新增")：
  子列表 -> [改了, C, D, 新增]
  原列表 -> [A, 改了, C, D, 新增, E]   <- 插到了原列表下标 4 的位置

sub.remove(0)：
  子列表 -> [C, D, 新增]
  原列表 -> [A, C, D, 新增, E]   <- 原列表也少了一个
```

`subList` 返回的是 `ArrayList$SubList`，它**不存数据**，只存
`[原列表引用, offset, size]` 三个值，所有读写都转发给原列表。

### 改原列表，子列表立刻失效

```java
List<String> parent = new ArrayList<>(List.of("A", "B", "C", "D", "E"));
List<String> sub = parent.subList(1, 4);
parent.add("F");                 // 结构性修改
System.out.println(sub);         // 炸
```

```
执行 parent.add("F") 之后，再访问子列表：
  打印 sub       -> ConcurrentModificationException
  sub.get(0)     -> ConcurrentModificationException
  sub.size()     -> ConcurrentModificationException
```

原因同样是 `modCount` 校验：子列表记着创建时原列表的 `modCount`，
原列表一增删，两边对不上，子列表的方法就抛 CME。

但 `set` 不算结构性修改，不会让子列表失效：

```
parent.set(0, ...) 之后 sub = [B, C]（正常）
```

### 视图特性的正当用法：批量删除一段

```java
list.subList(2, 5).clear();      // 一行删掉下标 2,3,4
```

```
原列表            : [0, 1, 2, 3, 4, 5, 6, 7, 8, 9]
subList(2,5).clear(): [0, 1, 5, 6, 7, 8, 9]   <- 一行删掉一整段
```

比手写循环清爽得多（手写还得注意倒序，否则下标会乱）。

只保留前 N 个元素的惯用写法：

```java
if (list.size() > keep) {
    list.subList(keep, list.size()).clear();
}
```

### 视图会导致内存泄漏

子列表持有原列表的引用，所以**原列表无法被 GC 回收**。典型事故代码：

```java
List<String> loadAndTakeFirst3() {
    List<String> huge = loadMillionRows();   // 100 万行
    return huge.subList(0, 3);               // 只要 3 条
}
```

调用方以为自己只持有 3 个元素，实际上整个 100 万行的数组都被钉在堆里。

实测（构造约 20 MB 的列表）：

```
子列表 size = 2，但它的 getClass() = java.util.ArrayList$SubList
只要它还活着，那 20 MB 一个字节都回收不了。
```

### 正确做法：要独立的一段就显式拷贝

```java
new ArrayList<>(parent.subList(1, 4))      // 独立，可变
List.copyOf(parent.subList(1, 4))          // 独立，不可变
parent.stream().skip(1).limit(3).toList()  // 独立，不可变
```

```
原列表改动后：[A, 原列表改了, C, D, E, 原列表加了]
  new ArrayList<>(subList(1,4)) -> [B, C, D]（独立，可变）
  List.copyOf(subList(1,4))     -> [B, C, D]（独立，不可变）
  stream().skip(1).limit(3)     -> [B, C, D]（独立，不可变）
```

**判断口诀：**

- 只在当前方法里读一下 → 直接用 `subList`，省一次拷贝
- 要往外返回 / 要长期持有 → 必须 `new ArrayList<>()` 或 `List.copyOf()` 包一层

### 实用场景：内存分页

```java
static <T> List<T> page(List<T> list, int pageNo, int pageSize) {
    int from = (pageNo - 1) * pageSize;
    if (from >= list.size()) {
        return List.of();                                  // 超出范围返回空，不抛异常
    }
    int to = Math.min(from + pageSize, list.size());       // 关键：Math.min 夹住上界
    return new ArrayList<>(list.subList(from, to));        // 拷贝，不返回视图
}
```

```
共 23 条，每页 10 条，共 3 页
  第 1 页: [数据1, ..., 数据10]
  第 2 页: [数据11, ..., 数据20]
  第 3 页: [数据21, 数据22, 数据23]
  第 4 页: []
```

两个要点：

- `toIndex` 必须用 `Math.min` 夹一下，否则最后一页会 `IndexOutOfBoundsException`
- 总页数向上取整：`(size + pageSize - 1) / pageSize`

---

## 12. 坑五：remove 的重载陷阱

> 配套代码：[`s03_traps/RemoveOverloadDemo.java`](demo/list/s03_traps/RemoveOverloadDemo.java)

`List` 接口有两个 `remove`：

```java
E remove(int index);         // 按下标删
boolean remove(Object o);    // 按元素删
```

元素类型是 `Integer` 时，这两个方法极易混淆。

### 现象

```java
List<String> strList = new ArrayList<>(List.of("10", "20", "30"));
List<Integer> intList = new ArrayList<>(List.of(10, 20, 30));

strList.remove("20");     // 按元素删
intList.remove(1);        // 按下标删！
```

```
strList.remove("20") -> [10, 30]（按元素删，符合预期）
intList.remove(1)    -> [10, 30]（按【下标】删，删掉了 20，不是删值为 1 的元素）
```

**编译器的选择规则**：重载决议优先选"不需要装箱"的那个。

- `remove(1)` → `int` 精确匹配 `remove(int index)`
- `remove(Integer.valueOf(1))` → 引用类型，匹配 `remove(Object o)`

**这个坑的危险之处：代码能编译、能运行、不报错，只是删错了元素。**

### 变量的声明类型会改变调用目标

```java
int value = 10;
list.remove(value);        // 走 remove(int)，当成下标

Integer boxed = 10;
list.remove(boxed);        // 走 remove(Object)，按值删
```

实测（列表是 `[10, 20, 30]`）：

```
int value = 10; list.remove(value) -> IndexOutOfBoundsException
  （它当成下标 10 了，而 size 只有 3。幸运的是这次报错了）
Integer boxed = 10; list.remove(boxed) -> [20, 30]   <- 这个是按值删
```

同一个数值 10，声明成 `int` 还是 `Integer`，行为完全不同。

### 想按值删，四种写法

```java
list.remove(Integer.valueOf(10));    // 1. 最清晰，推荐
list.remove((Integer) 10);           // 2. 强转，也常见
list.removeIf(x -> x == 10);         // 3. 意图最明确，还能删全部匹配
list.remove(list.indexOf(10));       // 4. 但 indexOf 返回 -1 时会抛异常，慎用
```

**推荐第 3 种 `removeIf`** —— 它根本不参与重载决议，没有歧义空间，而且能一次删掉所有匹配项。

### 两个 remove 对"找不到"的反应不同

```
列表：[10, 20, 30]（size = 3）
remove(10)                   -> IndexOutOfBoundsException: Index 10 out of bounds for length 3
remove(Integer.valueOf(999)) -> 返回 false，不抛异常
```

返回值类型也不一样：

| 方法 | 返回类型 | 含义 |
|------|---------|------|
| `remove(int)` | `E` | 被删掉的元素 |
| `remove(Object)` | `boolean` | 是否删掉了 |

### 好消息：只有 remove 有这个问题

```
indexOf(10)   = 0（参数是 Object，自动装箱，按值找）
contains(10)  = true（同上）
get(0)        = 10（只有一个 get(int)，按下标）
set(0, 99)    -> [99, 20, 30]（set(int, E)，第一个参数一定是下标）
```

`indexOf` / `contains` / `get` / `set` 都没有 `(int)` 和 `(Object)` 两个版本，所以不会出事。

### 关联问题：元素类型要对得上

```java
List<Integer> list = new ArrayList<>(List.of(1, 2, 3, 4));
list.removeAll(List.of(1L, 2L));     // 传的是 List<Long>
```

```
List<Integer>.removeAll(List<Long> [1L, 2L]) -> [1, 2, 3, 4]   <- 什么都没删！
List<Integer>.removeAll(List<Integer> [1, 2]) -> [3, 4]   <- 正确
```

原因：`removeAll` 的签名是 `removeAll(Collection<?> c)`，泛型是通配符，
所以传任何集合都能编译。判断相等用的是 `equals`，而：

```
Integer.valueOf(1).equals(1L) = false
```

`Integer.equals` 会先判断 `instanceof Integer`，`Long` 直接返回 `false`。

同样的问题适用于 `contains` / `containsAll` / `indexOf` / `retainAll`：

```
list.contains(1L)  = false   <- 悄悄返回 false
list.contains(1)   = true
```

**`Long` 和 `Integer` 混用是实际项目里的高发区：**

- 数据库主键是 `bigint` → Java 里是 `Long`
- 前端传的数字被 JSON 库解析成 `Integer`
- 两边一比较，永远 `false`，而且不报错

### 关于 null

`ArrayList` 允许存 `null`：

```
列表：[A, B, null, C]
contains(null) = true
indexOf(null)  = 2
remove(null)   -> [A, B, C]（能删掉）
```

但代价是每个消费方都得记得判空：

```java
for (String s : list) {
    if (s != null && s.startsWith("a")) { ... }   // 不判空就 NPE
}
```

排序时直接炸：

```
l2.sort(null) 按自然顺序排 -> NullPointerException
要排就用 Comparator.nullsFirst：[null, a, b]
```

**建议：List 里尽量不要放 `null`。** 需要表达"空"就用空字符串、`Optional`、
或者干脆不放这个元素。

### 检查清单

看到 `List<Integer>` 或 `List<Long>` 上的 `remove`，先问三个问题：

1. 我是想按下标删还是按值删？
2. 参数的**静态类型**是 `int` 还是 `Integer`？
3. 如果是按值删，有没有包一层 `Integer.valueOf()` 或改用 `removeIf`？

最省心的习惯：

- 按值删一律写 `removeIf(x -> x == 目标值)`，不给重载决议留余地
- 按下标删一律写 `remove(索引变量)`，并且变量名带 `index` / `idx`

---

## 13. 坑六：toArray 的类型

> 配套代码：[`s03_traps/ToArrayDemo.java`](demo/list/s03_traps/ToArrayDemo.java)

### toArray() 返回 Object[]，不是 String[]

```java
List<String> list = new ArrayList<>(List.of("A", "B", "C"));
String[] arr = (String[]) list.toArray();     // 能编译，运行时必炸
```

```
list.toArray() 的运行时类型：Object[]
ClassCastException: class [Ljava.lang.Object; cannot be cast to class [Ljava.lang.String;
```

原因：`ArrayList` 内部就是 `Object[]`，无参 `toArray` 直接 `Arrays.copyOf` 一份，
运行时类型仍是 `Object[]`。而 `Object[]` **不是** `String[]` 的子类型，强转必失败。

更根本的原因是**类型擦除**：泛型参数在运行时已经不存在，JVM 不知道这个 List 装的是 `String`。

### 正确写法

```java
String[] a1 = list.toArray(new String[0]);      // 经典写法
String[] a2 = list.toArray(String[]::new);      // JDK 11+，最推荐
String[] a3 = list.stream().toArray(String[]::new);
```

### 传入数组的长度怎么选

```
new String[0]  : 长度不够，方法内部新建一个刚好大小的 -> 长度 3
new String[3]  : 长度刚好，直接填进去 -> 长度 3
new String[5]  : 长度超了，多余位置填 null -> [A, B, C, null, null]，长度 5
```

**一律写 `new String[0]`。** 理由：

- 最简洁，不用算 `size()`
- 现代 JVM 下不比 `new String[size()]` 慢，JIT 能识别这个模式
- `new String[size()]` 反而有风险：如果中间列表被并发缩短，数组尾部会残留 `null`

### 基本类型数组：toArray 帮不了你

`List<Integer>` 和 `int[]` 之间没有现成的转换方法，必须走 Stream：

```java
// List<Integer> -> int[]
int[] arr = list.stream().mapToInt(i -> i).toArray();

// int[] -> List<Integer>
List<Integer> list = Arrays.stream(arr).boxed().toList();
```

注意 `mapToInt` 遇到 `null` 会 NPE：

```
List<Integer> 含 null 时 mapToInt -> NullPointerException
先过滤：[1, 2]
```

### 数组转 List 的四种写法对比

```
写法                                         可变?        联动?      类型
Arrays.asList(arr)                         只能 set     联动       Arrays$ArrayList
List.of(arr)                               不可变        不联动      ListN
new ArrayList<>(Arrays.asList(arr))        完全可变       不联动      ArrayList
Arrays.stream(arr).collect(toCollection)   完全可变       不联动      ArrayList
```

验证"联动"：

```
把 arr[0] 改成 "改了数组" 之后：
  Arrays.asList 的结果   -> [改了数组, B, C]   <- 跟着变了
  List.of 的结果         -> [A, B, C]   <- 没变
  new ArrayList 的结果   -> [A, B, C]   <- 没变
```

`List.of(arr)` 也有基本类型的坑：

```
List.of(Integer[]{1,2,3}) -> [1, 2, 3]，size = 3
List.of(int[]{1,2,3})     -> size = 1，元素是整个数组对象
```

### 二维与嵌套

```java
int[][] matrix = {{1, 2}, {3, 4}, {5, 6}};

// int[][] -> List<List<Integer>>
List<List<Integer>> nested = Arrays.stream(matrix)
        .map(row -> Arrays.stream(row).boxed().toList())
        .toList();                                          // [[1, 2], [3, 4], [5, 6]]

// 扁平化
List<Integer> flat = nested.stream().flatMap(List::stream).toList();   // [1,2,3,4,5,6]
```

打印二维数组要用 `deepToString`：

```
Arrays.toString(matrix)     -> [[I@7cca494b, [I@7ba...
Arrays.deepToString(matrix) -> [[1, 2], [3, 4], [5, 6]]
```

嵌套 List 的拷贝注意深浅：

```
浅拷贝后改内层：origin = [[a, 后加的]]，copy = [[a, 后加的]]   <- copy 也变了
逐层拷贝后：   origin = [[a, 后加的]]，copy = [[a]]   <- copy 没变
```

`new ArrayList<>(origin)` 只拷贝**外层**，内层 List 仍然是共享的同一个对象。
要真正独立，得逐层拷：

```java
List<List<String>> deep = origin.stream()
        .map(ArrayList::new)
        .collect(Collectors.toCollection(ArrayList::new));
```

### 速查

| 转换 | 写法 |
|------|------|
| `List<T>` → `T[]` | `list.toArray(T[]::new)` |
| `List<Integer>` → `int[]` | `list.stream().mapToInt(i -> i).toArray()` |
| `T[]` → `List<T>` 可变 | `new ArrayList<>(Arrays.asList(arr))` |
| `T[]` → `List<T>` 不可变 | `List.of(arr)` |
| `int[]` → `List<Integer>` | `Arrays.stream(arr).boxed().toList()` |

两条红线：

1. 不要写 `(T[]) list.toArray()`，一定 `ClassCastException`
2. 不要把基本类型数组传给 `asList` / `List.of`，会得到 `size=1` 的列表

---

# 第四部分：排序、查找、并发

## 14. 排序

> 配套代码：[`s04_sort/SortDemo.java`](demo/list/s04_sort/SortDemo.java)

### Comparable：给类定义一个天然顺序

```java
record Student(String name, int score, int age) implements Comparable<Student> {
    @Override
    public int compareTo(Student o) {
        return Integer.compare(this.score, o.score);     // 天然顺序：按分数升序
    }
}
```

之后 `Collections.sort(list)` 和 `list.sort(null)` 都会用这个顺序。

`compareTo` 的约定：

| 关系 | 返回 |
|------|------|
| `this < o` | 负数 |
| `this == o` | 0 |
| `this > o` | 正数 |

具体返回 -1 还是 -100 不重要，**只看符号**。

没实现 `Comparable` 的类直接 `sort` 会在运行时抛 `ClassCastException`——
编译期不报错，这点要注意。

`String`、`Integer` 等常用类都实现了 `Comparable`：

```
原始顺序：[banana, Apple, aardvark]
String 自然顺序（按 Unicode 码点）：[Apple, aardvark, banana]
'A' = 65，'a' = 97，所以所有大写开头的都排在小写前面
String.CASE_INSENSITIVE_ORDER   ：[aardvark, Apple, banana]（符合人的直觉）
```

### Comparator：临时指定另一种顺序

```java
list.sort(Comparator.comparingInt(Student::age));                  // 按年龄升序
list.sort(Comparator.comparingInt(Student::score).reversed());     // 按分数降序
list.sort(Comparator.comparing(Student::name));                    // 按姓名
```

写法演进：

```java
// JDK 7
new Comparator<Student>() {
    public int compare(Student a, Student b) { return a.score() - b.score(); }
}
// JDK 8
(a, b) -> Integer.compare(a.score(), b.score())
// 更好
Comparator.comparingInt(Student::score)
```

**`comparing` 和 `comparingInt` 的区别**：

- `comparing(Student::score)` —— 返回 `Integer`，每次比较都要装箱
- `comparingInt(Student::score)` —— 返回 `int`，无装箱，**优先用这个**

对应还有 `comparingLong` / `comparingDouble`。

中文排序要用 `Collator`，否则是按 Unicode 码点排的：

```java
list.sort(Comparator.comparing(Student::name, Collator.getInstance(Locale.CHINA)));
```

```
按姓名（Unicode）       ：[孙七, 张三, 李四, 王五, 赵六]
按姓名（中文拼音 Collator）：[李四, 孙七, 王五, 张三, 赵六]
```

### 多字段排序：reversed() 的位置很关键

这是一个高频错误点。

```java
// A: reversed 作用在整个组合比较器上
Comparator.comparingInt(Student::score).thenComparingInt(Student::age).reversed()

// B: reversed 只作用在 score 上
Comparator.comparingInt(Student::score).reversed().thenComparingInt(Student::age)
```

实测：

```
A: comparing(score).thenComparing(age).reversed()
   [孙七(92分,20岁), 李四(92分,19岁), 王五(85分,22岁), 张三(85分,20岁), 赵六(78分,21岁)]
   -> 两个字段都反了（92 分组里 20 岁排在 19 岁前面）

B: comparing(score).reversed().thenComparing(age)
   [李四(92分,19岁), 孙七(92分,20岁), 张三(85分,20岁), 王五(85分,22岁), 赵六(78分,21岁)]
   -> 只有 score 反了，age 仍是升序
```

**要"分数降、年龄升"必须用 B 的写法。** `reversed()` 是作用在它左边的**整个**比较器上的。

另一种等价写法：

```java
Comparator.comparingInt((Student s) -> -s.score()).thenComparingInt(Student::age)
```

### 处理 null

元素为 `null`：

```
列表：[B, A, null, C]
naturalOrder()                     -> NullPointerException
nullsFirst(naturalOrder())         -> [null, A, B, C]
nullsLast(naturalOrder())          -> [A, B, C, null]
```

字段为 `null`（更常见）：

```java
list.sort(Comparator.comparing(Item::price, Comparator.nullsLast(Comparator.naturalOrder())));
```

```
[A:30, B:null, C:10]
comparing(Item::price) -> NullPointerException
comparing(Item::price, nullsLast(naturalOrder())) -> [C:10, A:30, B:null]
```

`comparing` 的两参数版本 `comparing(keyExtractor, keyComparator)` 就是为这种情况设计的。

### 三种排序入口

```
Collections.sort(list)      -> 原地排序，JDK 1.2 老 API
list.sort(cmp)              -> 原地排序，JDK 8+，推荐
stream().sorted().toList()  -> 生成新列表，原列表不变
```

`Collections.sort` 内部就是调 `list.sort(c)`，两者完全等价。**新代码一律用 `list.sort(...)`**。

反转和打乱：

```
Collections.reverse(d)   -> [5, 4, 3, 2, 1]（原地反转）
d.reversed()             -> [1, 2, 3, 4, 5]（JDK 21，返回视图不改原列表）
Collections.shuffle(d, new Random(42)) -> [4, 3, 2, 1, 5]（固定种子，结果可复现）
Collections.max/min      -> max=5，min=1
```

> 写测试时 `shuffle` 一定要传固定种子的 `Random`，否则测试不可复现。

### 坑一：用相减实现 compare

```java
(a, b) -> a - b        // 看起来简洁，实际是 bug
```

两个 `int` 相减可能**溢出**，符号就反了：

```
a = 2147483647，b = -10
a - b              = -2147483639   <- 溢出成负数，判断为 a < b，错！
Integer.compare(a,b) = 1   <- 正确
```

排序结果：

```
列表 [MAX, -10, 0, MIN] 排序：
  用 (x,y) -> x - y        : [2147483647, -2147483648, -10, 0]   <- 顺序是错的
  用 Integer::compare      : [-2147483648, -10, 0, 2147483647]   <- 正确
```

**永远用 `Integer.compare` / `Long.compare` / `Double.compare`，不要手写减法。**
`Comparator.comparingInt(...)` 内部就是 `Integer.compare`，所以用它也是安全的。

浮点数更不能相减，因为有 `NaN` 和 `±0.0`：

```
Double.compare(0.0, -0.0)  = 1（认为 0.0 > -0.0）
Double.compare(Double.NaN, 1.0) = 1（认为 NaN 最大）
```

### 坑二：对不可变列表排序

```
List.of(3,1,2).sort(null)      -> UnsupportedOperationException
Arrays.asList(3,1,2).sort(null) -> [1, 2, 3]   <- 这个可以！
```

`Arrays.asList` 可以排序，因为排序只是反复 `set` 每个位置，不改变长度。

要排不可变列表，先拷贝或走 Stream：

```java
new ArrayList<>(immutable).sort(null);
immutable.stream().sorted().toList();
```

### 稳定排序

实测：

```
排序前：
  第一个85(85分,20岁)
  第一个92(92分,19岁)
  第二个85(85分,22岁)
  第二个92(92分,21岁)
按分数排序后：
  第一个85(85分,20岁)
  第二个85(85分,22岁)
  第一个92(92分,19岁)
  第二个92(92分,21岁)
```

两个 85 分的相对顺序没变，两个 92 分也没变 —— 这就是**稳定**。

- `List.sort` 用 TimSort，**保证稳定**
- `Arrays.sort` 对**对象数组**用 TimSort（稳定），对**基本类型数组**用双轴快排（不稳定）

稳定性的实用价值：**可以分多次排序来实现多字段排序**。

```java
list.sort(Comparator.comparingInt(Student::age));                // 先排次要字段
list.sort(Comparator.comparingInt(Student::score).reversed());   // 再排主要字段
```

效果等同于 `comparing(score).reversed().thenComparing(age)`。
在多字段条件是动态拼出来的场景下，这个技巧很有用。

### 坑三：比较器契约被破坏

`Comparator` 必须满足三条：

1. **反对称**：`compare(a,b)` 和 `compare(b,a)` 符号相反
2. **传递性**：`a>b` 且 `b>c`，则 `a>c`
3. **相等传递**：`a==b`，则 `compare(a,c)` 和 `compare(b,c)` 结果相同

实际项目里最常见的违规写法就一个：

```java
(a, b) -> a.getScore() > b.getScore() ? 1 : -1
```

相等时它返回 -1，违反了"相等必须返回 0"；同时也违反反对称性 —— `compare(a, a)` 返回 -1。

**危险的地方是它不一定立刻报错。** 实测（值在 0~9 之间随机，故意制造大量重复元素）：

```
    20 个元素，跑 20 次： 0 次抛异常
   100 个元素，跑 20 次： 6 次抛异常  -> Comparison method violates its general contract!
  1000 个元素，跑 20 次：20 次抛异常  -> Comparison method violates its general contract!
```

20 个元素时一次都不报（TimSort 对小数组走插入排序，不做契约检查），1000 个元素时次次都报。

**这就是为什么这类 bug 总是在开发环境测不出来、上线后数据量涨上去才爆。**

修法：改成 `Integer.compare(a.getScore(), b.getScore())`，或者直接用
`Comparator.comparingInt(X::getScore)`。

---

## 15. 查找

> 配套代码：[`s04_sort/SearchDemo.java`](demo/list/s04_sort/SearchDemo.java)

### 核心认知：List 的查找全靠 equals

没重写 `equals` 的类，所有查找方法都会"查不到"：

```java
class BadUser {
    final String name;
    BadUser(String name) { this.name = name; }
}

List<BadUser> list = new ArrayList<>(List.of(new BadUser("张三")));
list.contains(new BadUser("张三"));     // false
```

```
contains(new BadUser("张三")) = false   <- 明明内容一样，却是 false
indexOf(new BadUser("张三"))  = -1
contains(列表里那个对象本身)   = true（同一个对象才 true）
```

因为 `Object.equals` 比的是**内存地址**，两个 `new` 出来的对象地址不同。

重写 `equals` 之后就正常了。用 `record` 最省事 —— 它自动生成 `equals` / `hashCode` / `toString`：

```java
record RecordUser(String name) { }
list.contains(new RecordUser("张三"));   // true
```

**受影响的方法（全都靠 equals）：**

```
contains / containsAll / indexOf / lastIndexOf
remove(Object) / removeAll / retainAll
List.equals / Collections.frequency / Collections.disjoint
```

**所以：只要一个类的对象会被放进集合，就必须同时重写 `equals` 和 `hashCode`。**
（`hashCode` 对 List 不是必需的，但进 `HashSet` / `HashMap` 时必需，而且两者必须成对出现。）

### 按条件查找：用 Stream

`equals` 只能查"完全相等"。按条件查找要用 Stream：

```java
// 找第一个
Optional<Product> first = list.stream().filter(p -> p.price() > 100).findFirst();

// 找全部
List<Product> all = list.stream().filter(p -> "电子".equals(p.category())).toList();

// 判断存在
boolean any = list.stream().anyMatch(p -> p.price() > 1000);
boolean none = list.stream().noneMatch(p -> p.price() < 0);
boolean every = list.stream().allMatch(p -> p.price() > 0);

// 最大最小
Optional<Product> cheapest = list.stream().min(Comparator.comparingDouble(Product::price));
```

`anyMatch` / `noneMatch` / `allMatch` / `findFirst` 都是**短路操作**，找到结论就停，不会遍历完。

**找不到时的行为差异：**

```
indexOf 找不到          -> 返回 -1
stream().findFirst()    -> 返回 Optional.empty()
```

`Optional` 的好处是编译器强迫你处理"没找到"的情况：

```java
mgr.findById(999).map(Student::name).orElse("未找到");
mgr.findById(7).ifPresent(s -> System.out.println("找到了 " + s.name()));
Student s = mgr.findById(3).orElseThrow();
```

### Collections.binarySearch：必须先排序

```
有序列表：[10, 20, 30, 40, 50]
  binarySearch(30) = 2（下标 2）
  binarySearch(35) = -4
    找不到时返回 -(插入点) - 1，这里 35 该插在下标 3，所以返回 -4
    想算插入点：insertPoint = -(返回值) - 1 = 3
```

**最大的坑：列表无序时它安静地返回错误答案，不抛异常。**

```
无序列表：[30, 10, 50, 20, 40]
  binarySearch(30) = 0   <- 结果不可预期
  binarySearch(10) = -1   <- 明明在下标 1
```

用自定义 `Comparator` 时，**排序和查找必须用同一个 `Comparator`**：

```
按 v 排序后：[b1, c2, a3]
binarySearch(v=2, byV) = 1（只比 v，n 是什么都行）
换成 byName 去查       = -4   <- 比较器不一致，结果没意义
```

什么时候值得用 `binarySearch`？

- 列表本来就有序 + 查找次数多：O(log n) 比 `indexOf` 的 O(n) 快得多
- 如果为了查一次而专门排序（O(n log n)），不如直接 `indexOf`

### binarySearch 在 LinkedList 上等于白搭

实测 10 万个元素，1 万次 `binarySearch`：

```
  ArrayList  :     4 ms
  LinkedList :  3852 ms
```

`LinkedList` 不支持随机访问，`binarySearch` 会改用迭代器逐步走，
每次"跳转"都要实际走过去，优势全没了。

判断依据是 `RandomAccess` 标记接口：

```
ArrayList  implements RandomAccess ? true
LinkedList implements RandomAccess ? false
```

`RandomAccess` 是个**空标记接口**，不含任何方法，专门给这类算法做分支判断用。
`Collections` 里好几个方法都会检查它来选择实现路径。

### 几个实用工具方法

```
列表：[A, B, A, C, A]
  indexOf("A")                     = 0
  lastIndexOf("A")                 = 4
  Collections.frequency(list, "A") = 3
  Collections.disjoint(list, List.of("X")) = true（没有交集返回 true）
  Collections.indexOfSubList(list, List.of("A","C")) = 2（查子序列位置）
```

找出**所有**匹配的下标没有现成方法，自己写：

```java
List<Integer> indexes = new ArrayList<>();
for (int i = 0; i < list.size(); i++) {
    if ("A".equals(list.get(i))) {
        indexes.add(i);
    }
}
// [0, 2, 4]
```

统计每个元素的出现次数：

```java
Map<String, Long> counts = list.stream()
        .collect(Collectors.groupingBy(s -> s, Collectors.counting()));
// {A=3, B=1, C=1}
```

### 反复按 key 查找，就建索引

实测在 5 万个用户里按 id 查找，重复 2000 次：

```
  List + stream().filter :   512 ms
  先建 Map 再 get         :     0 ms
```

建 Map 本身是 O(n)，所以判断标准是**查找次数**：

- 只查 1~2 次 → 直接遍历，建索引不值得
- 查很多次 → 先 `toMap` 建索引，之后每次 O(1)

**这是循环里最常见的性能问题之一**（仅次于 N+1 查询）：

```java
// 坏：O(n*m)
for (Order o : orders) {                         // 1000 个订单
    User u = users.stream()                      // 每次都全表扫 5 万
            .filter(x -> x.id() == o.userId())
            .findFirst().orElse(null);
}

// 好：O(n+m)
Map<Long, User> index = users.stream().collect(Collectors.toMap(User::id, u -> u));
for (Order o : orders) {
    User u = index.get(o.userId());
}
```

> `Collectors.toMap` 遇到重复 key 会抛 `IllegalStateException`，
> 要用三参数版本指定合并策略：`toMap(User::id, u -> u, (a, b) -> a)`。

---

## 16. 线程安全

> 配套代码：[`s05_concurrent/ConcurrentListDemo.java`](demo/list/s05_concurrent/ConcurrentListDemo.java)

### 复现：ArrayList 并发写一定出错

10 个线程各往同一个 `ArrayList` 里 `add` 1 万个元素，期望 size = 100000：

```
第 1 轮：size =  14580（少了 85420 个），null 空洞 43 个
第 2 轮：size =  17482（少了 82518 个），null 空洞 765 个
第 3 轮：size =  22974（少了 77026 个），null 空洞 350 个
第 4 轮：size =  15731（少了 84269 个），null 空洞 1870 个
第 5 轮：size =  15321（少了 84679 个），null 空洞 135 个
```

> 这些数字每次运行都不一样，稳定的是"结果一定不对"。

三种可观察到的故障：

- **size 小于预期** —— 两个线程同时写同一个下标，后者覆盖前者
- **出现 null 空洞** —— size 已经自增，但元素还没写进去
- **`ArrayIndexOutOfBoundsException`** —— 扩容过程中另一个线程按旧容量写入

### 为什么：add 不是原子操作

`ArrayList.add` 的核心是两步：

```java
elementData[size] = e;   // 第一步：写入
size = size + 1;         // 第二步：改计数
```

线程 A 和 B 同时看到 `size = 5`：

```
A: elementData[5] = "a"
B: elementData[5] = "b"   <- 覆盖了 A 写的值
A: size = 6
B: size = 7               <- 下标 6 从没被写过，留下 null
```

结果：丢了一个元素，还多了一个 `null`。

扩容时更糟：A 正在把老数组拷到新数组，B 按老的 `elementData` 引用写入，
写进了即将被丢弃的数组，或者按新 `size` 写超出老数组长度 → 数组越界。

### 解法一：自己 synchronized

```java
synchronized (lock) {
    list.add(x);
}
```

```
size = 100000（期望 100000） 正确，耗时 27 ms
```

- 优点：锁的范围完全由你控制，**组合操作也能保证原子**
- 缺点：容易漏加（某个地方忘了就白锁）、容易锁错对象

### 解法二：Collections.synchronizedList

```java
List<Integer> list = Collections.synchronizedList(new ArrayList<>());
```

```
size = 100000（期望 100000） 正确，耗时 25 ms
类型：SynchronizedRandomAccessList
```

它把每个方法都用 `synchronized(mutex)` 包了一层，和 `Vector` 等价。

**但组合操作仍然不安全**（和第 6 节 `Vector` 的问题完全一样）：

```
    if (!list.contains(x)) { list.add(x); }   // 两次加锁，中间有缝
期望 100 个不重复元素，实际 size = 102，去重后 100
```

**还有一个容易漏的点：遍历必须自己加锁。**

```
直接增强 for 遍历 -> ConcurrentModificationException
```

`synchronizedList` 的 `iterator()` 方法本身没有加锁保护，JDK 文档里明确要求调用方手动同步：

```java
synchronized (list) {                 // 锁对象就是这个包装后的列表本身
    for (Integer v : list) { ... }
}
```

`Vector` 也是同样的问题，它的 `iterator` 也没有锁。

### 解法三：CopyOnWriteArrayList

```
10 个线程各 add 1000 个：size = 10000（期望 10000） 正确，耗时 97 ms
```

注意这里的规模只有前两种解法的 1/10，耗时却更高 —— **写操作的代价是 O(n)**。

实现要点：

```java
// 写：加锁 + 整个数组复制一份 + 换引用
// 读：直接读 volatile 数组引用，完全不加锁
final void setArray(Object[] a) { array = a; }   // array 字段是 volatile
```

好处是迭代器用快照，**永远不抛 CME**，遍历也不需要外部加锁。

坏处是写极慢、而且迭代器看不到新数据。

### 怎么选

| 场景 | 选择 |
|------|------|
| 单线程（绝大多数情况） | `ArrayList` |
| 局部变量，不逃逸出方法 | `ArrayList`（天然安全） |
| 读多写极少（监听器、配置） | `CopyOnWriteArrayList` |
| 读写都多 | 加锁的 `ArrayList`，或换数据结构 |
| 并发收集任务结果 | 用 `Future` 收集，别共享 List |
| 生产者消费者 | `BlockingQueue`，不是 List |

**最优先的思路是【不共享】：** 每个线程算自己的局部 List，最后在主线程合并。
这样完全不需要任何同步。

### Stream 并行的正确与错误写法

```java
// 正确：没有共享可变状态
List<Integer> result = IntStream.range(0, 100_000)
        .parallel().boxed()
        .filter(i -> i % 1000 == 0)
        .toList();
```

```
parallel().filter().toList() -> size = 100，前 5 个 [0, 1000, 2000, 3000, 4000]
结果正确且有序，内部用的是分治 + 合并。
```

```java
// 错误：并发写 ArrayList
List<Integer> result = new ArrayList<>();
stream.parallel().forEach(result::add);
```

```
实测 size = 28566（期望 100000），丢数据了
```

**`forEach` + 共享容器是并行流最常见的误用。** 正确做法是用 `collect` / `toList`，
让框架负责分治和合并。

### 局部变量天然安全

这一点值得单独强调：

```java
// 安全：list 是局部变量，每次调用都是新的，不被共享
List<Order> process(List<Row> rows) {
    List<Order> result = new ArrayList<>();
    for (Row row : rows) {
        result.add(convert(row));
    }
    return result;
}

// 危险：成员变量，Spring 的 @Service 是单例，被所有请求线程共享
@Service
class OrderService {
    private final List<Order> cache = new ArrayList<>();   // 并发 bug 的温床
}
```

**Spring 的 `@Service` / `@Controller` 默认是单例。** 在里面放可变的成员 List，
就是一个并发 bug，而且本地单并发测试 100% 测不出来。

---

# 第五部分：补充与收尾

## 17. 泛型与通配符

> 配套代码：[`s01_basics/GenericListDemo.java`](demo/list/s01_basics/GenericListDemo.java)

### 泛型解决什么

JDK 1.4 之前没有泛型，List 里什么都能放：

```java
List raw = new ArrayList();
raw.add("字符串");
raw.add(123);                      // 编译器不管
String s = (String) raw.get(1);    // ClassCastException
```

```
裸类型 List 内容：[字符串, 123, java.lang.Object@2a139a55]
取 raw.get(1) 强转成 String -> ClassCastException
```

泛型的两个收益：

1. 类型错误从**运行时**提前到**编译期**
2. 取值不用强转，代码干净

泛型参数必须是引用类型，所以没有 `List<int>`，只能 `List<Integer>`。

### `List<String>` 不是 `List<Object>` 的子类型

```java
List<Object> l = new ArrayList<String>();   // 编译错误
```

虽然 `String` 是 `Object` 的子类，但 `List<String>` 和 `List<Object>` 之间**没有任何继承关系**。
这叫泛型的**不变性**（invariant）。

为什么这么设计？假设允许：

```java
List<String> strings = new ArrayList<>();
List<Object> objects = strings;      // 假设这行合法
objects.add(123);                    // 往里塞了个 Integer
String s = strings.get(0);           // 取出来是 Integer，崩
```

### 对比：数组的协变是个设计缺陷

数组恰恰允许这种赋值：

```java
String[] strings = {"A", "B"};
Object[] objects = strings;          // 合法，数组是协变的
objects[0] = 123;                    // 编译通过，运行时才炸
```

```
objects[0] = 123;             -> ArrayStoreException
```

为了堵这个洞，**JVM 在每次数组写入时都要做一次类型检查**，这是实打实的运行时开销。

泛型选择了另一条路：编译期就不让你写出这种代码，代价是需要通配符 `?` 来恢复灵活性。
这也是"不要混用数组和泛型"的根本原因 —— 比如 `List<String>[]` 是非法的。

### ? extends T：能读，不能写

```java
static double sumAll(List<? extends Number> list) {
    double sum = 0;
    for (Number n : list) {        // 读：安全，取出来一定是 Number
        sum += n.doubleValue();
    }
    // list.add(1);                // 写：编译错误
    return sum;
}
```

```
sumAll(List<Integer>) = 6.0
sumAll(List<Double>)  = 4.0
```

**为什么不能 add**：编译器只知道"元素是 `Number` 的某个子类"，但不知道具体是哪个。
实参可能是 `List<Double>`，往里塞 `Integer` 就错了。

唯一能 add 的值是 `null` —— 因为 `null` 属于任何类型。

### ? super T：能写，读出来只是 Object

```java
static void addIntegers(List<? super Integer> list) {
    list.add(1);                   // 写：安全
    // Integer i = list.get(0);    // 读：编译错误
    Object o = list.get(0);        // 只能读成 Object
}
```

```
addIntegers(List<Number>) -> [1, 2]
addIntegers(List<Object>) -> [1, 2]
```

写是安全的：不管实参是 `List<Number>` 还是 `List<Object>`，`Integer` 都能放进去。
读只能当 `Object`，因为实参可能是 `List<Object>`，里面装的不一定是 `Integer`。

### 记忆口诀：PECS

**Producer Extends, Consumer Super**

- 这个集合是**给我提供数据**的 → `? extends`
- 这个集合是**接收我写入**的 → `? super`

JDK 自己就是这么用的：

```java
boolean addAll(Collection<? extends E> c)
// c 是数据来源（生产者），所以 extends

static <T> void copy(List<? super T> dest, List<? extends T> src)
// dest 接收数据（消费者）用 super，src 提供数据（生产者）用 extends
```

`addAll` 因为用了 `extends`，才能这样写：

```java
List<Number> target = new ArrayList<>();
target.addAll(List.of(1, 2));        // List<Integer>
target.addAll(List.of(1.5, 2.5));    // List<Double>
// 结果：[1, 2, 1.5, 2.5]
```

如果签名写成 `addAll(Collection<E> c)`，上面两行都会编译失败。

### `List<?>` 和 `List<Object>` 的区别

| 写法 | 能接收什么 | 能 add 吗 |
|------|-----------|----------|
| `List<Object>` | 只能是 `List<Object>` | 能 add 任何对象 |
| `List<?>` | **任何 List** | 只能 add `null` |
| `List`（裸类型） | 任何 List | 能 add，但无类型检查 |

所以要写一个能接收任意 List 的只读方法，用 `List<?>`：

```java
static void printAny(List<?> list) {
    System.out.println(list.size() + " 个元素：" + list);
}
printAny(List.of("A", "B"));
printAny(List.of(1, 2, 3));
```

`List<?>` 上能调 `size()` / `get(i)`（静态类型是 `Object`）/ `contains(x)` / `isEmpty()`，
不能调 `add(x)`。

### 类型擦除

```
List<String>  的 getClass() = java.util.ArrayList
List<Integer> 的 getClass() = java.util.ArrayList
两者 getClass() 相同？true
```

编译后泛型信息被擦除，运行时只剩 `ArrayList`。由此导致四个限制：

**a) 不能用 `instanceof` 判断具体泛型**

```java
if (list instanceof List<String>)   // 编译错误
if (list instanceof List<?>)        // 只能这样
```

**b) 可以用裸类型绕过泛型检查**

```java
List<String> strings = new ArrayList<>();
List rawRef = strings;
rawRef.add(123);                    // 绕过编译检查，成功塞进去了
String s = strings.get(0);          // 这里才炸
```

```
通过裸类型往 List<String> 里塞了个 Integer：[123]，size = 1
再 get(0) 当 String 用 -> ClassCastException
```

说明两件事：**泛型只是编译期的保障，不是运行时的**；
而且编译器在 `get` 的位置悄悄插入了强转。

**c) 重载不能只靠泛型参数区分**

```java
void f(List<String> l) {}
void f(List<Integer> l) {}   // 编译错误：擦除后签名一样
```

**d) 不能 `new T[]`**

这就是为什么 `toArray` 需要你传一个数组或 `String[]::new` 进去 ——
方法内部拿不到 `T` 的真实类型，只能靠你提供。

---

## 18. 综合案例

> 配套代码：[`s06_case/StudentManagerDemo.java`](demo/list/s06_case/StudentManagerDemo.java)

把前面的要点用在一个完整的小系统里：学生成绩管理。

### 领域模型用 record

```java
record Student(long id, String name, String className, int score) {
    Student {                                    // 紧凑构造器：校验放这里
        Objects.requireNonNull(name, "name 不能为 null");
        if (score < 0 || score > 100) {
            throw new IllegalArgumentException("分数必须在 0~100：" + score);
        }
    }

    boolean passed() { return score >= 60; }
}
```

两个好处：

- **自动有 `equals` / `hashCode`**，所以 `contains` / `removeAll` / `indexOf` 都能正常工作
- **紧凑构造器是做校验的最佳位置**：对象一旦存在就一定合法

```
添加重复 id -> IllegalArgumentException: id 已存在：1
分数 150    -> IllegalArgumentException: 分数必须在 0~100：150
添加 null   -> NullPointerException: 学生不能为 null
```

### 字段封装

```java
class StudentManager {
    private final List<Student> students = new ArrayList<>();   // final + 构造时初始化

    List<Student> getAll() {
        return List.copyOf(students);          // 防御性返回：不可变拷贝
    }
}
```

```
getAll() 返回类型：ListN
外部调用 clear() -> UnsupportedOperationException
内部数据完好，仍有 7 人
```

如果 `getAll()` 写成 `return students;`，外部一句 `getAll().clear()` 就能清空整个管理器 ——
封装彻底失效。

### 查询：Optional 与空列表

```java
Optional<Student> findById(long id) {
    return students.stream().filter(s -> s.id() == id).findFirst();
}

List<Student> findByClass(String className) {
    return students.stream().filter(s -> className.equals(s.className())).toList();
}
```

```
findById(3)   -> 王五
findById(999) -> 未找到
findById(999) 的原始返回值：Optional.empty

findByClass("一班")  -> 3 人
findByClass("九班")  -> 0 人，返回的是 []，不是 null
所以调用方可以直接遍历，不用先判空（循环执行 0 次，没有 NPE）
```

### 增删改

```java
// 删：用 removeIf，避开 remove(int) 重载陷阱
boolean removeById(long id) {
    return students.removeIf(s -> s.id() == id);
}

// 批量删：先收集，再 removeAll，不在遍历中修改
List<Student> removeFailed() {
    List<Student> removed = students.stream().filter(s -> !s.passed()).toList();
    students.removeAll(removed);
    return removed;
}

// 改：record 不可变，所以是 set(i, 新对象) 整体替换
boolean updateScore(long id, int newScore) {
    for (int i = 0; i < students.size(); i++) {
        Student old = students.get(i);
        if (old.id() == id) {
            students.set(i, new Student(old.id(), old.name(), old.className(), newScore));
            return true;   // set 不是结构性修改，不会触发 CME
        }
    }
    return false;
}
```

```
改分数前：5 孙七   一班      45分 D
改分数后：5 孙七   一班      61分 C
删除 id=6：true，剩 7 人
删除 id=6（再来一次）：false（已经没有了）
清理不及格学生，删掉 1 人：[3 王五   二班      58分 D]
剩余 6 人，全部及格：true
```

### 排序：排拷贝，不动内部顺序

```java
List<Student> sortedByScore() {
    List<Student> copy = new ArrayList<>(students);     // 先拷贝
    copy.sort(Comparator.comparingInt(Student::score).reversed()
            .thenComparing(Student::name));
    return copy;
}

List<Student> topN(int n) {
    return students.stream()
            .sorted(Comparator.comparingInt(Student::score).reversed())
            .limit(n)
            .toList();
}
```

```
=== 按分数降序（同分按姓名）===
  7 吴九   三班     100分 A
  2 李四   一班      92分 A
  4 赵六   二班      92分 A
  1 张三   一班      85分 B
  ...

=== 内部顺序没被排序影响 ===
  getAll() 第一个还是：1 张三   一班      85分 B
```

### 统计：三个常用的 Collectors

```java
// 分组
Collectors.groupingBy(Student::className, LinkedHashMap::new, Collectors.toList())

// 分组后聚合
Collectors.groupingBy(Student::className, LinkedHashMap::new, Collectors.averagingInt(Student::score))

// 二分
Collectors.partitioningBy(Student::passed, Collectors.mapping(Student::name, Collectors.toList()))
```

```
一班：3 人 -> 张三、李四、孙七
二班：3 人 -> 王五、赵六、郑十
三班：2 人 -> 周八、吴九

各班平均分：
  一班: 74.0
  二班: 72.0
  三班: 89.0

及格/不及格分区：
  不及格：[王五, 孙七]
  及格：[张三, 李四, 赵六, 周八, 吴九, 郑十]

整体：最高 100，最低 45，平均 77.00，总分 616，人数 8
按等级计数：{A=3, B=1, C=2, D=2}
```

两个细节：

- `groupingBy` 默认返回 `HashMap`，**顺序不确定**。传 `LinkedHashMap::new` 保持插入顺序，输出才稳定
- `summaryStatistics()` 一次拿到 max / min / average / sum / count，不用遍历五遍

```java
var stats = list.stream().mapToInt(Student::score).summaryStatistics();
```

### 分页

```java
List<Student> page(int pageNo, int pageSize) {
    List<Student> sorted = sortedByScore();
    int from = (pageNo - 1) * pageSize;
    if (from < 0 || from >= sorted.size()) {
        return List.of();                                  // 越界返回空，不抛异常
    }
    int to = Math.min(from + pageSize, sorted.size());
    return new ArrayList<>(sorted.subList(from, to));      // 拷贝，不返回视图
}
```

```
第 1 页（3 条）/ 第 2 页（3 条）/ 第 3 页（2 条）/ 第 4 页（0 条）：空
```

### 这个案例用到的九个要点

1. 字段 `private final List`，构造时初始化
2. 对外返回 `List.copyOf()`，不暴露内部引用
3. 查询返回 `Optional` / 空列表，不返回 `null`
4. 按值删一律用 `removeIf`，避开 `remove(int)` 重载陷阱
5. 批量删先收集再 `removeAll`，不在遍历中修改
6. 排序排拷贝，不动内部顺序；`Comparator` 用组合而非手写 `compare`
7. 分页用 `Math.min` 夹 `toIndex`，并拷贝 `subList` 而不是返回视图
8. 元素类型用 `record`，白拿 `equals` / `hashCode`
9. 校验放在 `record` 的紧凑构造器里，对象一旦存在必然合法

---

## 19. 常见误区

**误区 1：`List` 的"有序"是指排好序了**

不是。有序指**插入顺序被保留**。想按大小排要自己调 `sort`。
真正"自动保持排序"的是 `TreeSet` / `TreeMap`。

**误区 2：`new ArrayList<>()` 的初始容量是 10**

是 0。第一次 `add` 时才分配长度 10 的数组。

**误区 3：`LinkedList` 的增删比 `ArrayList` 快**

只有"已经持有迭代器"时才快。按下标 `add(i, e)` 实测 `ArrayList` 快 26 倍（见第 5 节）。

**误区 4：`ConcurrentModificationException` 是多线程才会出现的**

单线程最常见。它的含义是"迭代期间集合被结构性修改"，和线程无关。

**误区 5：遍历中删除只要 `try-catch` 住 CME 就行**

不行。CME 是"尽力而为"的检测，**删倒数第二个元素时根本不抛异常，而是静默漏删**（见第 8 节）。
catch 住只会掩盖问题。

**误区 6：`Arrays.asList()` 返回的是 `ArrayList`**

返回 `Arrays$ArrayList`，定长，不能 `add` / `remove`，而且和原数组联动。

**误区 7：`Collections.unmodifiableList()` 返回的是不可变列表**

返回的是**视图**。原列表一变，它跟着变。要真不可变得先拷贝：`List.copyOf(src)`。

**误区 8：`List.of()` 返回的列表完全不可变**

只保证**结构**不可变。如果元素本身是可变对象（如 `StringBuilder`、带 setter 的 POJO），
内容照样能改。

**误区 9：`subList()` 返回一个新列表**

返回**视图**。改它影响原列表，改原列表让它抛 CME，而且会导致原列表无法 GC。

**误区 10：`list.remove(1)` 删的是值为 1 的元素**

`List<Integer>` 上删的是**下标 1**。按值删要写 `remove(Integer.valueOf(1))` 或 `removeIf`。

**误区 11：`(String[]) list.toArray()` 可以强转**

一定 `ClassCastException`。`toArray()` 的运行时类型是 `Object[]`。要写 `toArray(String[]::new)`。

**误区 12：`(a, b) -> a - b` 是个合法的 Comparator**

大数时相减会溢出，符号反过来。用 `Integer.compare(a, b)`。

**误区 13：比较器写错了会立刻报错**

元素少于 32 个时 TimSort 走插入排序，不做契约检查。实测 20 个元素 0 次报错，
1000 个元素次次报错（见第 14 节）。

**误区 14：`Vector` 线程安全，所以多线程用它就对了**

方法级加锁只保证单个方法原子。`if (!v.contains(x)) v.add(x);` 这种组合操作照样出错。

**误区 15：`CopyOnWriteArrayList` 是 `ArrayList` 的线程安全版，可以直接替换**

它的写操作是 O(n)，实测 2 万次 `add` 慢 261 倍。只适合读多写极少。

**误区 16：`List<String>` 可以赋值给 `List<Object>`**

不行，泛型是不变的。要接收任意 List 用 `List<?>`。

**误区 17：`list.contains(1L)` 能找到 `List<Integer>` 里的 1**

返回 `false`。`Integer.equals(Long)` 永远是 `false`，而且不报错。

**误区 18：空结果应该返回 `null`**

返回 `List.of()`。调用方可以直接遍历，少写一堆判空。

---

## 20. 分级练习题

### 入门（对应第 1~3 节）

**1.** 下面代码输出什么？

```java
List<String> list = new ArrayList<>(List.of("A", "B", "C"));
list.add(1, "X");
list.set(0, "Y");
System.out.println(list.indexOf("B") + " " + list.size());
```

<details>
<summary>答案</summary>

`2 4`

`add(1, "X")` 后是 `[A, X, B, C]`，`set(0, "Y")` 后是 `[Y, X, B, C]`。
`B` 在下标 2，size 是 4。

</details>

**2.** `list.add(list.size(), "x")` 和 `list.set(list.size(), "x")` 哪个合法？为什么？

<details>
<summary>答案</summary>

`add` 合法（等价于尾部追加），`set` 抛 `IndexOutOfBoundsException`。

- `add(index, e)` 的合法范围是 `[0, size]`
- `set(index, e)` 的合法范围是 `[0, size-1]`

`add` 允许等于 `size` 是因为"在末尾之后插入"是有意义的；
`set` 必须替换一个已存在的元素。

</details>

**3.** 为什么 `List<int>` 编译不过？`int[]` 和 `List<Integer>` 该怎么选？

<details>
<summary>答案</summary>

泛型参数必须是引用类型，`int` 是基本类型。

选择标准：元素是基本类型**且**数量极大（百万级以上）时用 `int[]`，省内存（`List<Integer>`
每个元素是一个对象，开销约 4 倍）。其余场景一律用 `List`。

</details>

### 中级（对应第 4~13 节）

**4.** 一个空 `ArrayList` 连续 `add` 40 个元素，底层数组被创建/扩容了几次？容量序列是什么？

<details>
<summary>答案</summary>

5 次。容量序列 `0 → 10 → 15 → 22 → 33 → 49`。

公式 `newCapacity = oldCapacity + (oldCapacity >> 1)`，即 1.5 倍。
第 1 次 `add` 时从 0 分配到 10，之后在第 11、16、23、34 个元素时各扩容一次。

</details>

**5.** 下面代码的输出是什么？不只是"抛异常"，想清楚具体行为。

```java
List<String> list = new ArrayList<>(List.of("A", "B", "C", "C"));
for (String s : list) {
    if ("C".equals(s)) {
        list.remove(s);
    }
}
System.out.println(list);
```

<details>
<summary>答案</summary>

输出 `[A, B, C]`，**不抛异常**，但只删掉一个 C。

走查：`next()` 返回下标 2 的 "C" 后 `cursor = 3`，`size = 4`。
`remove` 之后 `size` 变成 3。`hasNext()` 判断 `cursor(3) != size(3)` 为 `false`，
循环结束，`next()` 再没执行过，所以 `checkForComodification` 没机会跑。

把列表改成 `List.of("A", "C", "B", "C")` 就会抛 CME —— 这是同一个 bug 的另一种表现。

</details>

**6.** 下面三行各输出什么？

```java
List<Integer> a = new ArrayList<>(List.of(10, 20, 30));
a.remove(1);
System.out.println(a);

List<Integer> b = new ArrayList<>(List.of(10, 20, 30));
b.remove(Integer.valueOf(10));
System.out.println(b);

List<Integer> c = new ArrayList<>(List.of(10, 20, 30));
System.out.println(c.remove(99));
```

<details>
<summary>答案</summary>

```
[10, 30]          // remove(int) 按下标，删掉下标 1 的 20
[20, 30]          // remove(Object) 按值，删掉值为 10 的元素
抛 IndexOutOfBoundsException     // remove(99) 走 remove(int)，下标 99 越界
```

第三行不是输出 `false` —— 那是 `remove(Integer.valueOf(99))` 的行为。

</details>

**7.** 下面代码为什么抛异常？怎么改？

```java
List<String> list = Arrays.asList("A", "B", "C");
list.add("D");
```

<details>
<summary>答案</summary>

`UnsupportedOperationException`。`Arrays.asList` 返回的 `Arrays$ArrayList` 底层是定长数组，
只实现了 `get` / `set` / `size`，`add` 走父类 `AbstractList` 的默认实现，直接抛异常。

改法：`List<String> list = new ArrayList<>(Arrays.asList("A", "B", "C"));`
或 `new ArrayList<>(List.of("A", "B", "C"))`。

注意 `list.set(0, "X")` 是可以的 —— 这是 `Arrays.asList` 和 `List.of` 的关键区别。

</details>

**8.** 下面代码输出什么？

```java
List<String> origin = new ArrayList<>(List.of("A", "B", "C"));
List<String> view = Collections.unmodifiableList(origin);
origin.add("D");
System.out.println(view);
```

<details>
<summary>答案</summary>

`[A, B, C, D]`。

`unmodifiableList` 返回的是**视图**，不是拷贝。它只阻止通过这个引用修改，
不阻止通过原引用修改。要真正的不可变快照用 `List.copyOf(origin)`。

</details>

**9.** 下面代码的两处输出分别是什么？

```java
List<Integer> parent = new ArrayList<>(List.of(1, 2, 3, 4, 5));
List<Integer> sub = parent.subList(1, 4);
sub.set(0, 99);
System.out.println(parent);        // 第一处

parent.add(6);
System.out.println(sub);           // 第二处
```

<details>
<summary>答案</summary>

第一处：`[1, 99, 3, 4, 5]` —— 改子列表会写穿到原列表。

第二处：抛 `ConcurrentModificationException` —— 原列表结构性修改后，
子列表的 `modCount` 校验失败。

</details>

**10.** 写一个方法，把 `List<Integer>` 转成 `int[]`，再写一个反向的。

<details>
<summary>答案</summary>

```java
int[] toArray(List<Integer> list) {
    return list.stream().mapToInt(i -> i).toArray();
}

List<Integer> toList(int[] arr) {
    return Arrays.stream(arr).boxed().toList();         // 不可变
    // 要可变：Arrays.stream(arr).boxed().collect(Collectors.toCollection(ArrayList::new))
}
```

两个陷阱：

- `list.toArray()` 得不到 `int[]`，只能得到 `Object[]`
- `Arrays.asList(arr)` 传 `int[]` 会得到 `size=1` 的 `List<int[]>`
- `mapToInt` 遇到 `null` 元素会 NPE，必要时先 `filter(Objects::nonNull)`

</details>

### 进阶（对应第 14~17 节）

**11.** 下面比较器有什么问题？在什么条件下会暴露？

```java
list.sort((a, b) -> a.getScore() > b.getScore() ? 1 : -1);
```

<details>
<summary>答案</summary>

两个问题：

1. 相等时返回 -1，违反"相等必须返回 0"
2. 违反反对称性：`compare(a, a)` 返回 -1

暴露条件：**元素数量 ≥ 32 且有足够多的重复值**时，TimSort 会抛
`IllegalArgumentException: Comparison method violates its general contract!`

实测 20 个元素一次都不报，1000 个元素次次都报。所以这是典型的"开发环境测不出、
上线后数据量涨上去才爆"的 bug。

改成 `Comparator.comparingInt(X::getScore)`。

</details>

**12.** 要实现"按分数降序，同分按年龄升序"，下面哪个对？

```java
// A
Comparator.comparingInt(Student::score).thenComparingInt(Student::age).reversed()
// B
Comparator.comparingInt(Student::score).reversed().thenComparingInt(Student::age)
```

<details>
<summary>答案</summary>

**B 对。**

`reversed()` 作用在它左边的**整个**比较器上。A 的写法把 score 和 age 两个字段都反了，
结果是"分数降序，同分按年龄降序"。

</details>

**13.** `List<? extends Number>` 和 `List<? super Integer>` 分别能做什么不能做什么？用一句口诀概括。

<details>
<summary>答案</summary>

| | 读 | 写 |
|---|---|---|
| `List<? extends Number>` | 能，得到 `Number` | 不能（只能 `add(null)`） |
| `List<? super Integer>` | 只能得到 `Object` | 能 `add(Integer)` |

口诀：**PECS**，Producer Extends, Consumer Super。
集合给我提供数据用 `extends`，集合接收我写入用 `super`。

</details>

**14.** 为什么 `addAll` 的签名是 `addAll(Collection<? extends E> c)` 而不是 `addAll(Collection<E> c)`？

<details>
<summary>答案</summary>

因为 `c` 是数据来源（生产者）。用 `extends` 才能这样调用：

```java
List<Number> target = new ArrayList<>();
target.addAll(List.of(1, 2));        // List<Integer>
target.addAll(List.of(1.5, 2.5));    // List<Double>
```

如果签名是 `Collection<E>`，上面两行都会编译失败 —— 因为 `List<Integer>` 不是 `Collection<Number>`。

</details>

**15.** 下面代码在 10 个线程并发执行时会发生什么？列出三种可能的故障。

```java
List<Integer> list = new ArrayList<>();
// 10 个线程各执行 10000 次 list.add(i)
```

<details>
<summary>答案</summary>

1. **size 小于 100000** —— 两个线程同时写同一个下标，后者覆盖前者
2. **列表里出现 `null`** —— `size` 已自增但元素还没写进去
3. **`ArrayIndexOutOfBoundsException`** —— 扩容过程中另一个线程按旧容量写入

根因：`add` 的 `elementData[size] = e;` 和 `size++` 两步不是原子的。

实测 size 通常只剩 1.5 万左右。

</details>

**16.** 下面哪种做法是对的？为什么？

```java
// A
List<Integer> result = new ArrayList<>();
IntStream.range(0, 100000).parallel().boxed().forEach(result::add);

// B
List<Integer> result = IntStream.range(0, 100000).parallel().boxed().toList();
```

<details>
<summary>答案</summary>

**B 对。**

A 是并发写同一个 `ArrayList`，实测会丢数据（size 可能只有 2 万多）或直接抛
`ArrayIndexOutOfBoundsException`。

B 没有共享可变状态，框架内部用分治 + 合并，结果正确而且有序。

**"`forEach` + 共享容器"是并行流最常见的误用。** 要收集结果就用 `collect` / `toList`。

</details>

### 实战设计题

**17.** 设计一个 `RecentSearches` 类，保存用户最近的 10 个搜索词，要求：
重复搜索同一个词时把它移到最前面，超过 10 个丢弃最旧的，对外提供只读的列表。

<details>
<summary>答案</summary>

```java
public class RecentSearches {
    private static final int MAX = 10;
    private final LinkedList<String> items = new LinkedList<>();

    public void add(String keyword) {
        Objects.requireNonNull(keyword);
        items.remove(keyword);              // 先移除已存在的（按值删，String 没有重载陷阱）
        items.addFirst(keyword);            // 插到最前
        while (items.size() > MAX) {
            items.removeLast();             // 丢弃最旧的
        }
    }

    public List<String> getItems() {
        return List.copyOf(items);          // 防御性返回
    }
}
```

几个考察点：

- "移到最前面"需要先删再插，不能只插
- 这是 `LinkedList`（或 `ArrayDeque`）少数合适的场景：频繁头部插入 + 尾部删除。
  但列表只有 10 个元素，用 `ArrayList` + `add(0, x)` 性能上毫无差别，可读性更好
- 对外返回必须是拷贝，否则调用方能清空你的历史记录
- 如果要线程安全（多个请求线程共享），整个 `add` 方法要加锁 ——
  因为 `remove` + `addFirst` + `removeLast` 是组合操作，换成 `Vector` 没用

更简洁的实现是用 `LinkedHashMap` 的 LRU 模式，但那就不是 List 的题了。

</details>

**18.** 一个方法返回 `List<Order>`，现在要给它加缓存。下面的实现有什么问题？

```java
private final Map<Long, List<Order>> cache = new HashMap<>();

public List<Order> getOrders(long userId) {
    return cache.computeIfAbsent(userId, this::loadFromDb);
}
```

<details>
<summary>答案</summary>

三个问题：

1. **返回的是缓存里那个列表的引用。** 调用方一句 `getOrders(1).clear()`
   就把缓存数据清空了，而且没人知道。应该 `return List.copyOf(...)`。

2. **`HashMap` 不是线程安全的。** 多个请求线程并发 `computeIfAbsent` 会出问题，
   应该用 `ConcurrentHashMap`。

3. **缓存没有上限和过期。** 这是内存泄漏，`userId` 越多内存占用越大。
   应该用 Caffeine / Guava Cache 之类带淘汰策略的实现。

修正版：

```java
private final Map<Long, List<Order>> cache = new ConcurrentHashMap<>();

public List<Order> getOrders(long userId) {
    return cache.computeIfAbsent(userId, id -> List.copyOf(loadFromDb(id)));
}
```

缓存里直接存不可变列表，这样连每次返回时的拷贝都省了 —— 不可变对象可以放心共享。

</details>

---

## 21. 速查表

### 创建

| 需求 | 写法 |
|------|------|
| 空的可变列表 | `new ArrayList<>()` |
| 知道大概容量 | `new ArrayList<>(1000)` |
| 带初始元素的可变列表 | `new ArrayList<>(List.of("A", "B"))` |
| 不可变常量列表 | `List.of("A", "B")` |
| 不可变拷贝 | `List.copyOf(src)` |
| 空列表（作为返回值） | `List.of()` |
| 从数组来（可变） | `new ArrayList<>(Arrays.asList(arr))` |
| 从数组来（不可变） | `List.of(arr)` |

### 常用操作

| 操作 | 方法 |
|------|------|
| 尾部添加 | `add(e)` |
| 下标插入 | `add(i, e)`，合法范围 `[0, size]` |
| 按下标删 | `remove(i)`，返回被删元素 |
| 按值删 | `remove(Object)` 或 `removeIf(...)` |
| 条件删 | `removeIf(x -> ...)` |
| 替换 | `set(i, e)`，合法范围 `[0, size-1]` |
| 全部替换 | `replaceAll(x -> ...)` |
| 交集 | `retainAll(other)`（原地） |
| 差集 | `removeAll(other)`（原地） |
| 排序 | `list.sort(cmp)` |
| 第一个 / 最后一个 | `getFirst()` / `getLast()`（JDK 21） |
| 反转 | `Collections.reverse(list)`（原地）/ `list.reversed()`（视图，JDK 21） |

### 转换

| 转换 | 写法 |
|------|------|
| `List<T>` → `T[]` | `list.toArray(T[]::new)` |
| `List<Integer>` → `int[]` | `list.stream().mapToInt(i -> i).toArray()` |
| `int[]` → `List<Integer>` | `Arrays.stream(arr).boxed().toList()` |
| `List` → `Set` 去重 | `new LinkedHashSet<>(list)`（保序）/ `new HashSet<>(list)` |
| `List` → `Map` 建索引 | `list.stream().collect(toMap(X::id, x -> x, (a,b) -> a))` |
| `List` → 字符串 | `String.join(", ", list)` 或 `collect(joining(", "))` |
| 嵌套 `List` 扁平化 | `nested.stream().flatMap(List::stream).toList()` |

### 五个"看起来一样其实不一样"

| A | B | 差别 |
|---|---|------|
| `remove(1)` | `remove(Integer.valueOf(1))` | 按下标 vs 按值 |
| `Arrays.asList(...)` | `List.of(...)` | 可 `set` vs 完全不可变；联动数组 vs 不联动 |
| `unmodifiableList(src)` | `List.copyOf(src)` | 视图（跟着变） vs 拷贝（不变） |
| `subList(a, b)` | `new ArrayList<>(subList(a, b))` | 视图（双向联动） vs 独立拷贝 |
| `Collections.reverse(l)` | `l.reversed()` | 原地修改 vs 返回视图 |

### 四个必须记住的异常

| 异常 | 什么时候抛 |
|------|-----------|
| `ConcurrentModificationException` | 迭代期间增删元素（单线程也会） |
| `UnsupportedOperationException` | 对不可变 / 定长列表做不支持的操作 |
| `IndexOutOfBoundsException` | 下标越界；`set(size)` 也算 |
| `IllegalArgumentException: Comparison method violates...` | 比较器违反契约，且元素 ≥ 32 个 |

### 实现类选型

| 场景 | 选择 |
|------|------|
| 默认（95% 的情况） | `ArrayList` |
| 队列 / 栈 / 双端操作 | `ArrayDeque` |
| 读极多写极少 | `CopyOnWriteArrayList` |
| 需要去重 | `LinkedHashSet`（保序）/ `HashSet` |
| 需要按 key 查找 | `HashMap` |
| 需要自动排序 | `TreeSet` / `TreeMap` |
| 生产者消费者 | `BlockingQueue` |
| ~~`Vector` / `Stack` / `LinkedList` 当 List 用~~ | 都不要用 |

---
s
## 22. 一句话总结

**List 的全部复杂性来自一件事：它是可变的、有身份的对象，而很多 API 返回的是视图而不是拷贝。**

记住这三组对立，大部分坑就避开了：

| | 安全的 | 危险的 |
|---|--------|--------|
| **拷贝 vs 视图** | `new ArrayList<>(src)`、`List.copyOf(src)` | `subList()`、`unmodifiableList()`、`Arrays.asList(arr)` |
| **不可变 vs 可变** | `List.of()` 作为常量和返回值 | 把内部可变 List 直接 `return` 出去 |
| **改值 vs 改结构** | 遍历中 `set` / `replaceAll` | 遍历中 `add` / `remove` |

### 初级工程师记住五条

1. **默认用 `ArrayList`。** 不要因为听说"链表增删快"就用 `LinkedList`（实测反而慢 26 倍）。
2. **遍历中删元素用 `removeIf`。** 用增强 for + `list.remove()` 的后果是抛 CME
   **或者静默漏删**，取决于元素位置。
3. **`List<Integer>` 上按值删必须写 `removeIf` 或 `remove(Integer.valueOf(x))`。**
   `remove(1)` 删的是下标。
4. **`Arrays.asList()` 不能 `add`，而且和原数组联动。** 要可变列表就 `new ArrayList<>()` 包一层。
5. **方法返回空结果时返回 `List.of()`，不要返回 `null`。**

### 中级工程师记住五条

1. **`subList()` 是视图。** 要往外返回必须 `new ArrayList<>()` 包一层，否则既会联动、
   又会把整个原列表钉在堆里。
2. **`Collections.unmodifiableList()` 不是不可变。** 防御性返回要写 `List.copyOf()`。
3. **比较器永远用 `Integer.compare` / `Comparator.comparingInt`。** 手写 `a - b`
   会溢出，手写 `a > b ? 1 : -1` 会在数据量大了之后抛契约异常。
4. **频繁 `contains` 就换 `Set`，反复按 key 查就先建 `Map` 索引。** 实测差距 4800 倍，
   这是数据结构问题，优化循环写法没用。
5. **`Vector` / `synchronizedList` 的方法级加锁挡不住组合操作。**
   `if (!list.contains(x)) list.add(x);` 在它们上面照样产生重复。

### 最重要的一条

**Spring 的 `@Service` / `@Controller` 是单例，被所有请求线程共享。
在里面放可变的成员 List，就是一个并发 bug。**

实测 10 个线程并发写同一个 `ArrayList`，10 万次 `add` 只剩 1.5 万个元素。
这类 bug 在本地单并发测试下 100% 测不出来，上线后在流量高峰随机出现，而且很难复现。

**局部变量天然安全，成员变量（尤其 `static`）是危险区。**

---

## 附：本文实测环境

| 项 | 值 |
|---|---|
| JDK | OpenJDK 21.0.11（2026-04-21 LTS） |
| 系统 | macOS（darwin） |
| CPU 核数 | 12（`Runtime.getRuntime().availableProcessors()` 实测） |
| 配套代码 | [`demo/list/`](demo/list/README.md)，17 个独立可运行程序 |

文中标注"实测"的输出都来自本机实际运行。但要区分三类数字：

- **每次运行都不同的**：并发丢数据量（14580、17482、22974 等）、
  并发组合操作产生的重复数（213、205、208）、比较器契约违反的触发次数
- **可比较但不固定的**：各种耗时数据（6147 ms、1290 ms、266 μs 等），
  只用来说明量级差异。换机器或换 JDK 版本会得到不同的数
- **稳定的**：异常类型、容量序列（0→10→15→22→33→49）、
  各种 API 的返回值和行为（`[A, B, 删]`、`UnsupportedOperationException` 等）、
  正确与错误实现之间的差异方向

**读到"实测"二字时，请区分这三类。** 把一次运行的具体毫秒数当成固定值记下来，
是学集合与性能时最容易犯的错误。

### 配套代码怎么跑

```bash
cd demo/list/s03_traps
javac -encoding UTF-8 *.java
java IterationRemoveDemo
```

`ArrayListGrowthDemo` 的第 1 节要看真实容量，需要额外参数：

```bash
java --add-opens java.base/java.util=ALL-UNNAMED ArrayListGrowthDemo
```

完整说明见 [`demo/list/README.md`](demo/list/README.md)。

### 相关文档

- [Java 基础之包装类](Java基础之包装类.md) —— `List<Integer>` 的装箱拆箱、`Integer` 缓存池
- [Java 基础之 Object 类](Java基础之Object类.md) —— `equals` / `hashCode` 的正确重写方式
- [Java 基础之多线程](Java基础之多线程.md) —— 第 16 节线程安全部分的完整背景
