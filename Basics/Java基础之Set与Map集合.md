// 2026-11-22

# Java 基础之 Set 与 Map 集合

> **为什么两者合成一篇**：`HashSet` 内部就是一个 `HashMap`（value 存一个固定的常量对象），
> `LinkedHashSet` / `TreeSet` 同理分别基于 `LinkedHashMap` / `TreeMap`。
> 拆成两篇会把哈希表原理讲两遍。
>
> 本文只讲**重点**和**实际会踩的坑**，代码都是片段不是完整程序。
> 标注"实测"的输出在 **JDK 21.0.11 / macOS / 12 核** 上实际运行得到。

---

## 目录

1. [List / Set / Map 的区别](#1-list--set--map-的区别)
2. [集合框架全景](#2-集合框架全景)

**Set**

3. [Set 的三个实现](#3-set-的三个实现)
4. [去重的本质：equals + hashCode](#4-去重的本质equals--hashcode)
5. [Set 的四个坑](#5-set-的四个坑)
6. [Set 常用操作](#6-set-常用操作)

**Map**

7. [Map 的四个实现](#7-map-的四个实现)
8. [HashMap 底层原理](#8-hashmap-底层原理)
9. [Map 的六个坑](#9-map-的六个坑)
10. [JDK 8+ 必会的七个方法](#10-jdk-8-必会的七个方法)

**收尾**

11. [三者互相转换](#11-三者互相转换)
12. [选型速查](#12-选型速查)
13. [分级面试要点](#13-分级面试要点)
14. [常见误区](#14-常见误区)

---

## 1. List / Set / Map 的区别

### 总表

| | **List** | **Set** | **Map** |
|---|---------|---------|---------|
| 存什么 | 单个元素 | 单个元素 | 键值对 |
| 元素可重复 | ✅ 可以 | ❌ 不可以 | key 不可以，value 可以 |
| 保留插入顺序 | ✅ 一定保留 | 看实现 | 看实现 |
| 有下标 | ✅ `get(0)` | ❌ 没有 | ❌ 只能按 key |
| 继承 `Collection` | ✅ | ✅ | ❌ **不继承** |
| 判重依据 | 不判重 | `equals` + `hashCode` | key 的 `equals` + `hashCode` |
| 典型实现 | `ArrayList` | `HashSet` | `HashMap` |
| 查找复杂度 | O(n) | **O(1)** | **O(1)** |

### 三句话记住分工

```java
List<String> names  = ...;   // 我要一串数据，顺序重要，可以有重复
Set<String>  tags   = ...;   // 我要一堆数据，不能重复，顺序不重要
Map<Long, User> idx = ...;   // 我要按 id 快速查到人
```

### 直观对比

```java
List<String> list = new ArrayList<>(List.of("B", "A", "B"));
Set<String>  set  = new HashSet<>(List.of("B", "A", "B"));
Map<String,Integer> map = Map.of("B", 1, "A", 2);

list  // [B, A, B]   顺序保留、重复保留
set   // [A, B]      顺序丢了、重复去掉
map   // {A=2, B=1}  按 key 存取
```

### 关键区别一：Map 不属于 Collection

实测：

```
Map 是 Collection 的子接口吗 = false
Set 是 Collection 的子接口吗 = true
HashMap 实现的接口 = [interface java.util.Map, Cloneable, Serializable]
```

所以 `Map` 没有 `iterator()`，不能直接增强 `for` 遍历，必须先转成视图：

```java
for (Map.Entry<K,V> e : map.entrySet()) { ... }   // 最常用
for (K key : map.keySet()) { ... }
for (V val : map.values()) { ... }
```

### 关键区别二：Set 其实就是"只有 key 的 Map"

实测用反射看 `HashSet` 的内部字段：

```
HashSet 的 map 字段类型 = java.util.HashMap
内容 = {A=java.lang.Object@6438a396}
```

`HashSet` 源码核心就三行：

```java
private transient HashMap<E, Object> map;
private static final Object PRESENT = new Object();   // 所有 value 共用这一个对象

public boolean add(E e) {
    return map.put(e, PRESENT) == null;               // 完全委托给 HashMap
}
```

**推论：凡是关于 `HashMap` 的结论（哈希冲突、扩容、`hashCode` 要求），对 `HashSet` 全部成立。**

### 关键区别三：查找性能差几千倍

在 10 万个元素里查最后一个，重复 2 万次（实测自 List 篇）：

```
List.contains :  1290 ms   O(n)，最多比 10 万次 equals
Set.contains  :   266 μs   O(1)，算一次 hash
相差约 4841 倍
```

**所以：频繁 `contains` 是换数据结构的信号，不是优化循环的信号。**

### 怎么选

```
要存一组数据
├─ 需要下标 / 允许重复 / 必须保留顺序      → List（ArrayList）
├─ 需要去重
│   ├─ 不关心顺序（最快）                  → HashSet
│   ├─ 要保留插入顺序                      → LinkedHashSet
│   └─ 要自动排序                          → TreeSet
└─ 需要按「键」查值
    ├─ 不关心顺序（最快）                  → HashMap
    ├─ 要保留插入顺序 / 做 LRU             → LinkedHashMap
    ├─ 要按 key 排序 / 范围查询            → TreeMap
    └─ 多线程                              → ConcurrentHashMap
```

---

## 2. 集合框架全景

```
          Iterable
             ↑
         Collection                          Map（独立，不继承 Collection）
    ┌────────┼────────┐                ┌──────┼──────┬──────────────┐
   List     Set     Queue           HashMap  LinkedHashMap  TreeMap  ConcurrentHashMap
    │        │        │                │
ArrayList  HashSet  ArrayDeque    （Hashtable 已淘汰）
LinkedList LinkedHashSet
Vector     TreeSet
```

**对应关系（记住这张就不用背实现类了）：**

| Set | 底层就是 | Map |
|-----|---------|-----|
| `HashSet` | → | `HashMap` |
| `LinkedHashSet` | → | `LinkedHashMap` |
| `TreeSet` | → | `TreeMap` |

---

## 3. Set 的三个实现

| | `HashSet` | `LinkedHashSet` | `TreeSet` |
|---|-----------|-----------------|-----------|
| 底层 | `HashMap` | `LinkedHashMap`（哈希表 + 双向链表） | `TreeMap`（红黑树） |
| 顺序 | **无序**（不保证） | **插入顺序** | **排序**（自然序或 `Comparator`） |
| 增删查 | O(1) | O(1) | **O(log n)** |
| 允许 null | ✅ 一个 | ✅ 一个 | ❌ **抛 NPE** |
| 判重依据 | `equals` + `hashCode` | `equals` + `hashCode` | **`compareTo` / `Comparator`** |
| 额外内存 | 低 | 比 HashSet 多一条双向链表 | 每个节点存父/左/右/颜色 |

实测遍历顺序：

```
插入顺序      : [banana, apple, cherry, date]
HashSet       : [banana, date, apple, cherry]  ← 既不是插入序也不是排序
LinkedHashSet : [banana, apple, cherry, date]  ← 插入序
TreeSet       : [apple, banana, cherry, date]  ← 字典序
```

> **`HashSet` 的顺序不是随机的，是由 `hash` 值决定的固定顺序。** 同样的元素同样的插入过程，
> 每次运行结果一样（`String` 的 `hashCode` 是确定的）。但它**不保证**任何顺序，
> 换 JDK 版本或改变插入顺序都可能变 —— 所以**绝不能依赖它**。

### TreeSet 的额外能力

只有 `TreeSet` 能做范围查询（它是 `NavigableSet`）：

```java
TreeSet<Integer> ts = new TreeSet<>(List.of(10, 20, 30, 40, 50));

ts.first();            // 10    最小
ts.last();             // 50    最大
ts.floor(35);          // 30    ≤35 的最大值
ts.ceiling(35);        // 40    ≥35 的最小值
ts.lower(30);          // 20    <30 的最大值
ts.higher(30);         // 40    >30 的最小值
ts.headSet(30);        // [10, 20]        <30
ts.tailSet(30);        // [30, 40, 50]    ≥30
ts.subSet(20, 40);     // [20, 30]        左闭右开
ts.descendingSet();    // [50, 40, 30, 20, 10]
ts.pollFirst();        // 取出并删除最小值
```

**需要"找最接近的值""取一个区间"时，`TreeSet` / `TreeMap` 是唯一选择。**
`HashSet` 做这些只能全量遍历。

### 怎么选

- **默认 `HashSet`** —— 90% 的场景只是要去重
- **要稳定的遍历输出**（日志、接口返回、单元测试断言）→ `LinkedHashSet`
- **要排序或范围查询** → `TreeSet`

---

## 4. 去重的本质：equals + hashCode

这是 Set 和 Map 唯一真正重要的原理，也是面试必问。

### 判重的两步流程

```
add(e) / put(k,v)
   ↓
1. 算 hashCode()，定位到桶（数组下标）
   ↓
2. 桶里没东西 → 直接放进去
   桶里有东西 → 逐个用 equals() 比
                ├─ 有相等的 → Set 丢弃新元素 / Map 覆盖 value
                └─ 都不相等 → 挂到这个桶后面（链表/红黑树）
```

**两步缺一不可**：`hashCode` 决定"去哪个桶找"，`equals` 决定"是不是同一个"。

### 不重写会怎样（实测）

```java
class BadUser {                      // 没重写 equals / hashCode
    final String name;
    BadUser(String n) { name = n; }
}

new HashSet<>(List.of(new BadUser("张三"), new BadUser("张三")))
```

```
BadUser  size = 2  [张三, 张三]       ← 去重失效！
GoodUser size = 1  [张三]             ← 重写后正常

bad.contains(new BadUser("张三")) = false   ← 查也查不到
```

因为 `Object.hashCode()` 基于内存地址，两个 `new` 出来的对象 hash 不同，
直接落到不同的桶 —— `equals` 根本没机会被调用。

### 两条铁律

**铁律一：重写 `equals` 必须同时重写 `hashCode`。**

- 只重写 `equals`：两个"相等"的对象 hash 不同 → 分到不同桶 → 去重失效
- 只重写 `hashCode`：hash 相同进了同一个桶，但 `equals` 比地址 → 仍然判为不同

**铁律二：`equals` 用哪些字段，`hashCode` 就用哪些字段。**

```java
// 最省事的做法：用 record，自动生成 equals / hashCode / toString
record User(long id, String name) { }

// 手写时用 Objects 工具类
@Override public boolean equals(Object o) {
    if (this == o) return true;
    if (o == null || getClass() != o.getClass()) return false;
    User u = (User) o;
    return id == u.id;                              // 只用 id
}
@Override public int hashCode() {
    return Objects.hash(id);                        // 也只用 id
}
```

> **凡是会被放进集合的类，优先用 `record`。** 它自动把两个方法写对，而且天然不可变
> （正好避开下一节的坑）。

### hashCode 写得差会退化成 O(n)

```java
@Override public int hashCode() { return 1; }     // 合法，但所有元素挤在同一个桶
```

这样写**结果是对的**（`equals` 仍会被调用），但哈希表退化成一条链表/红黑树，
查找从 O(1) 变成 O(log n) 甚至 O(n) —— 白白浪费了哈希表。

---

## 5. Set 的四个坑

### 坑 1：元素是可变对象，改了字段就找不到了

**这是最隐蔽、后果最严重的一个。** 实测：

```java
class MutableKey { String name; /* equals/hashCode 用 name */ }

MutableKey k = new MutableKey("原名");
Set<MutableKey> set = new HashSet<>();
set.add(k);

k.name = "改名了";        // 修改字段
```

```
修改前 contains = true
修改后 contains = false       ← 找不到了
但它还在集合里：[改名了]，size = 1
remove 也删不掉：false，size 仍是 1    ← 彻底成了"幽灵元素"
```

**元素还在集合里，但你既查不到、也删不掉**，只能靠遍历才能看见它。

原因：`add` 时按旧 hash 放进了 A 桶，改字段后 hash 变了，`contains` 去 B 桶找，当然找不到。

**结论：Set 的元素、Map 的 key，必须用不可变对象。**

```java
record User(long id, String name) { }     // ✅ 字段 final，天生安全
String / Integer / Long / enum            // ✅ JDK 的不可变类
带 setter 的 POJO                          // ❌ 危险
```

实在要用可变对象，就**只用不会变的字段**参与 `equals` / `hashCode`（比如数据库主键 id）。

### 坑 2：TreeSet 判重用 compareTo，不是 equals

实测：

```java
record Item(String id, int price) implements Comparable<Item> {
    public int compareTo(Item o) { return Integer.compare(price, o.price); }
}

Item a = new Item("A", 100);
Item b = new Item("B", 100);     // 价格相同，id 不同
```

```
a.equals(b) = false，a.compareTo(b) = 0

HashSet size = 2（按 equals，两个都留）
TreeSet size = 1（按 compareTo，去重了！）
TreeSet 内容 = [Item[id=A, price=100]]
```

**同一组数据，`HashSet` 说有 2 个，`TreeSet` 说有 1 个。** `b` 被静默丢弃了。

`TreeSet` / `TreeMap` 从不调用 `equals`，只看 `compareTo` 是否返回 0。

**所以 `compareTo` 返回 0 时，`equals` 应该返回 `true`** —— 这是 `Comparable` 的文档约定。
不一致就会出现上面这种"换个集合结果不一样"的情况。

修法：`compareTo` 里把所有参与 `equals` 的字段都比上，最后用唯一键兜底：

```java
public int compareTo(Item o) {
    int c = Integer.compare(price, o.price);
    return c != 0 ? c : id.compareTo(o.id);      // 价格相同再比 id
}
```

### 坑 3：TreeSet / TreeMap 不允许 null

实测各实现的 null 支持：

| | null key / 元素 | null value |
|---|---|---|
| `HashMap` | ✅ 允许（只能一个） | ✅ 允许（多个） |
| `HashSet` | ✅ 允许 | — |
| `LinkedHashMap` | ✅ 允许 | ✅ 允许 |
| **`TreeMap` / `TreeSet`** | ❌ **NPE** | value 可以 |
| **`Hashtable`** | ❌ **NPE** | ❌ **NPE** |
| **`ConcurrentHashMap`** | ❌ **NPE** | ❌ **NPE** |
| `Map.of()` / `Set.of()` | ❌ **NPE** | ❌ **NPE** |

实测报错信息：

```
TreeSet.add(null)  : NullPointerException: Cannot invoke
                     "java.lang.Comparable.compareTo(Object)" because "k1" is null
Hashtable.put(null,"v") : NullPointerException: Cannot invoke "Object.hashCode()"
ConcurrentHashMap.put("k",null) : NullPointerException
```

`TreeSet` 的原因很直白：它要调 `null.compareTo(...)`。

> **`ConcurrentHashMap` 不允许 null value 是故意设计的**：并发环境下 `get` 返回 `null` 时，
> 你无法区分"key 不存在"和"值就是 null"，而且没法用 `containsKey` 补救（两次调用之间状态会变）。
> 这是作者 Doug Lea 明确说过的设计取舍。

### 坑 4：Set 没有下标，拿"第一个元素"很别扭

```java
set.get(0);                         // ❌ 编译错误，Set 没有 get(int)

set.iterator().next();              // ✅ 但空集合会抛 NoSuchElementException
set.stream().findFirst();           // ✅ 返回 Optional，更安全
((TreeSet<T>) set).first();         // ✅ 仅 TreeSet
new ArrayList<>(set).get(0);        // 能用但要拷贝整个集合，别在循环里写
```

**而且 `HashSet` 的"第一个"是无意义的**（顺序不保证）。
如果业务上确实存在"第一个"的概念，说明你要的是 `List` 或 `LinkedHashSet`。

---

## 6. Set 常用操作

### 交并差

```java
Set<String> a = new HashSet<>(Set.of("A", "B", "C"));
Set<String> b = Set.of("B", "C", "D");

new HashSet<>(a).retainAll(b);   // 交集 [B, C]
new HashSet<>(a).removeAll(b);   // 差集 [A]
new HashSet<>(a).addAll(b);      // 并集 [A, B, C, D]
a.containsAll(b);                // 是否包含全部
Collections.disjoint(a, b);      // 是否没有交集
```

**三个方法都是原地修改调用者**，所以上面都先 `new HashSet<>(a)` 拷一份。

### 去重（最高频用法）

```java
// 去重，不关心顺序
new HashSet<>(list);

// 去重 + 保留原顺序（更常用）
new LinkedHashSet<>(list);
list.stream().distinct().toList();          // 等价，内部用 LinkedHashSet

// 按对象的某个字段去重（Set 做不到，要用 Map）
list.stream()
    .collect(Collectors.toMap(User::id, u -> u, (x, y) -> x))
    .values();
```

> `distinct()` 靠的也是 `equals` + `hashCode`，元素没重写照样去不掉。

### 不可变 Set

```java
Set.of("A", "B")        // 不可变，不允许 null，顺序不保证
Set.copyOf(src)         // 不可变拷贝
Collections.emptySet()  // 空集合
```

注意 `Set.of()` **有重复元素会直接抛异常**（不是静默去重）：

```java
Set.of("A", "A");       // IllegalArgumentException: duplicate element: A
```

这是刻意设计 —— 写出重复元素说明代码有问题，早报错比静默吞掉好。

---

## 7. Map 的四个实现

| | `HashMap` | `LinkedHashMap` | `TreeMap` | `ConcurrentHashMap` |
|---|-----------|-----------------|-----------|---------------------|
| 底层 | 数组+链表+红黑树 | HashMap + 双向链表 | 红黑树 | 数组+链表+红黑树 + CAS |
| 顺序 | 无序 | 插入序 / 访问序 | 按 key 排序 | 无序 |
| 增删查 | O(1) | O(1) | O(log n) | O(1) |
| 线程安全 | ❌ | ❌ | ❌ | ✅ |
| null key/value | 都允许 | 都允许 | key 不行 | **都不行** |
| 什么时候用 | **默认** | 保序 / LRU | 排序 / 范围查询 | 多线程 |

> `Hashtable` 已淘汰：整个方法加 `synchronized`（粒度太粗），不允许 null，
> 而且**方法级加锁挡不住组合操作**。新代码一律用 `ConcurrentHashMap`。

### LinkedHashMap 的两个模式

```java
new LinkedHashMap<>();                      // 插入顺序（默认）
new LinkedHashMap<>(16, 0.75f, true);       // 第三个参数 accessOrder = true → 访问顺序
```

`accessOrder = true` 时，每次 `get` 都会把该条目移到链表末尾。
配合重写 `removeEldestEntry` 就是一个 **LRU 缓存**，实测：

```java
LinkedHashMap<Integer,String> lru = new LinkedHashMap<>(16, 0.75f, true) {
    @Override protected boolean removeEldestEntry(Map.Entry<Integer,String> e) {
        return size() > 3;                  // 超过 3 个就淘汰最久未访问的
    }
};
```

```
放入 1,2,3        : [1, 2, 3]
访问 1 之后        : [2, 3, 1]      ← 1 被移到最后
放入 4（超容量）   : [3, 1, 4]      ← 最久未用的 2 被淘汰
```

**20 行代码一个 LRU，这是面试高频手写题。** 但生产环境用 Caffeine —— 它有并发支持、
按权重/时间淘汰、统计命中率，而上面这个既不线程安全也没有过期机制。

### TreeMap 的范围查询

和 `TreeSet` 一样的导航方法，再加上按 key 取区间：

```java
TreeMap<Integer,String> tm = new TreeMap<>();
tm.firstKey() / lastKey();
tm.floorKey(35) / ceilingKey(35);
tm.headMap(30) / tailMap(30) / subMap(20, 40);
tm.descendingMap();
tm.firstEntry() / pollFirstEntry();
```

典型场景：按时间范围查数据、按分数段找等级、IP 段归属查询。

---

## 8. HashMap 底层原理

这一节是中高级面试的核心考点。

### 结构：数组 + 链表 + 红黑树

```
table（Node[] 数组，长度必须是 2 的幂）
 ┌───┐
 │ 0 │ → null
 │ 1 │ → Node(k1,v1) → Node(k2,v2)              链表（冲突少时）
 │ 2 │ → null
 │ 3 │ → TreeNode ⟵红黑树⟶ TreeNode              红黑树（冲突多时）
 │...│
 └───┘
```

### 五个关键常量

| 常量 | 值 | 含义 |
|------|---|------|
| `DEFAULT_INITIAL_CAPACITY` | 16 | 默认容量 |
| `DEFAULT_LOAD_FACTOR` | 0.75 | 负载因子，`阈值 = 容量 × 0.75` |
| `TREEIFY_THRESHOLD` | 8 | 链表转红黑树的阈值 |
| `UNTREEIFY_THRESHOLD` | 6 | 红黑树退化成链表的阈值 |
| `MIN_TREEIFY_CAPACITY` | 64 | **容量小于 64 时不树化，而是先扩容** |

### 容量与扩容（实测）

用反射读 `table.length` 和 `threshold`：

```
new HashMap<>()        capacity = null(未分配)  threshold = 0     size = 0
放 12 个元素后          capacity = 16           threshold = 12    size = 12
放第 13 个元素后        capacity = 32           threshold = 24    size = 13
new HashMap<>(20)      capacity = null(未分配)  threshold = 32
new HashMap<>(100)     capacity = null(未分配)  threshold = 128
```

四个结论：

1. **`new HashMap<>()` 不会立刻分配数组**，第一次 `put` 才分配（懒加载，和 `ArrayList` 一样）
2. **`size > threshold` 时扩容，容量翻倍**（16→32→64...），不是 1.5 倍
3. **指定的初始容量会被向上取整到 2 的幂**：传 20 得到 32，传 100 得到 128
4. 分配数组前，`threshold` 字段临时存的是"初始容量"

### 为什么容量必须是 2 的幂

定位桶下标的代码：

```java
int index = (n - 1) & hash;      // n 是容量
```

用 `&` 而不是 `%`，因为位运算快得多。但 `(n-1) & hash` 等价于 `hash % n` **只在 n 是 2 的幂时成立**：

```
n = 16 → n-1 = 15 = 0b1111     低 4 位全是 1，& 的结果均匀分布在 0~15
n = 15 → n-1 = 14 = 0b1110     最低位永远是 0，所有奇数下标永远用不到，一半桶浪费
```

所以构造时会调 `tableSizeFor()` 把你传的数向上取整到 2 的幂。

### hash() 的扰动函数

```java
static final int hash(Object key) {
    int h;
    return (key == null) ? 0 : (h = key.hashCode()) ^ (h >>> 16);
}
```

**为什么要异或高 16 位？** 因为 `(n-1) & hash` 只用到 hash 的**低位**。
容量 16 时只看低 4 位，`hashCode` 的高 16 位完全被丢弃。

```
hashCode = 0x7FFF0000   高位有差异，低位全 0
不扰动：(16-1) & 0x7FFF0000 = 0        → 全挤在 0 号桶
扰动后：高位被异或进低位，差异体现出来 → 分布均匀
```

一行代码把高位信息"搅拌"到低位，成本极低，收益很大。

**另外注意第一行：`key == null` 时 hash 直接是 0**，所以 `HashMap` 的 null key 固定放在 0 号桶，
而且只能有一个。

### 树化：实测结论和网上流传的不一样

```java
if (binCount >= TREEIFY_THRESHOLD - 1)    // binCount >= 7
    treeifyBin(tab, hash);
```

实测（构造 hashCode 全相同的 key 强制冲突，容量给到 128 避免扩容干扰）：

```
桶内 7 个元素时，节点类型 = Node
桶内 8 个元素时，节点类型 = Node        ← 注意！8 个还是链表
桶内 9 个元素时，节点类型 = TreeNode    ← 插入第 9 个才树化
```

**很多文章说"链表长度达到 8 就转红黑树"，这是不准确的。**
准确说法是：**桶内已有 8 个节点、再插入第 9 个时触发树化**（`binCount` 从 0 开始计数，
插入第 9 个时 `binCount = 7` 才满足条件）。

还有一个前提常被忽略：

```java
if (tab.length < MIN_TREEIFY_CAPACITY)    // 容量 < 64
    resize();                             // 先扩容，不树化
```

**容量小于 64 时，链表再长也不树化，而是扩容。** 因为扩容能把元素分散开，
比维护红黑树更划算。所以实际想观察树化，必须先把容量撑到 64 以上。

> 退化阈值是 6 而不是 8，是为了留一个缓冲区：如果都用 8，
> 在 8 附近反复增删会导致树化/退化来回震荡。

### 为什么选 8 这个数字

JDK 源码注释里给了答案：理想的哈希分布下，桶内节点数服从泊松分布，
一个桶里有 8 个元素的概率约 **0.00000006**（六千万分之一）。

所以**正常情况下根本不会树化**。真的树化了，说明：

- `hashCode` 写得太差（比如固定返回常量）
- 或者遭遇了哈希碰撞攻击（早年 Web 框架的 DoS 漏洞就是这么来的）

红黑树是个**兜底机制**，把最坏情况从 O(n) 降到 O(log n)，不是常规路径。

### 扩容（resize）的优化

JDK 8 的一个巧妙优化：**扩容时不需要重新计算 hash**。

容量从 16 变 32，`(n-1)` 从 `0b01111` 变成 `0b11111`，只多看了一位。
所以元素的新位置只有两种可能：

```
原位置不变        （该 bit 是 0）
原位置 + 旧容量    （该 bit 是 1）
```

```java
if ((e.hash & oldCap) == 0) {      // 判断新增的那一位
    // 留在低位链表 → 新下标 = 原下标
} else {
    // 进高位链表 → 新下标 = 原下标 + oldCap
}
```

一个桶的链表被拆成"低位链表"和"高位链表"两条，各自整体搬过去，省掉了 hash 计算。

### JDK 7 vs JDK 8

| | JDK 7 | JDK 8+ |
|---|-------|--------|
| 结构 | 数组 + 链表 | 数组 + 链表 + **红黑树** |
| 插入链表 | **头插法** | **尾插法** |
| 扩容后链表顺序 | **倒置** | 保持原有相对顺序 |
| 并发扩容后果 | **可能形成环 → `get` 死循环、CPU 100%** | 不会成环，但仍会丢数据 |

**JDK 7 并发扩容成环是面试经典题**：头插法在两个线程同时扩容时，
可能把链表的 `next` 指针接成 `A→B→A`，之后任何遍历到这个桶的 `get` 都会无限循环。

JDK 8 改成尾插法解决了成环，**但 `HashMap` 在 JDK 8 下依然不是线程安全的** ——
并发 `put` 仍会丢数据、`size` 不准。

### 负载因子为什么是 0.75

空间和时间的折中：

- 调大（如 1.0）：数组更满，哈希冲突变多，链表变长 → 查询变慢
- 调小（如 0.5）：冲突少，但数组一半空着 → 浪费内存，且扩容更频繁

0.75 是在"冲突概率"和"空间利用率"之间经过数学推导的平衡点，**不要去改它**。

### 初始容量怎么给

```java
// ❌ 想存 100 个，直接传 100
new HashMap<>(100);     // 容量 128，阈值 96，放到第 97 个就扩容了

// ✅ 按 size / 0.75 + 1 算
new HashMap<>((int) (100 / 0.75f) + 1);     // 134 → 容量 256，不会扩容

// ✅ 更省事（Guava）
Maps.newHashMapWithExpectedSize(100);
```

`HashSet` 的构造方法内部就是这么算的：

```java
public HashSet(Collection<? extends E> c) {
    map = new HashMap<>(Math.max((int) (c.size() / .75f) + 1, 16));
}
```

---

## 9. Map 的六个坑

### 坑 1：key 用可变对象

和第 5 节的坑 1 完全一样（`HashSet` 就是 `HashMap`）。实测：

```
修改 key 的字段前：get = 值
修改 key 的字段后：get = null      ← 查不到，也删不掉
```

**Map 的 key 必须不可变。** 优先用 `String` / `Long` / `enum` / `record`。

### 坑 2：用 get() != null 判断 key 是否存在

实测：

```java
map.put("k", null);        // HashMap 允许 null value
```

```
get("k")       = null
get("k")!=null = false     ← 误判为「key 不存在」
containsKey    = true      ← 正确答案
```

**判断"存在"一律用 `containsKey`**，不要用 `get() != null`。

这个坑在"用 Map 做缓存，null 表示查过但没结果"的场景下尤其致命 ——
会导致每次都去穿透查数据库（缓存穿透）。

### 坑 3：遍历中删除

```java
for (String key : map.keySet()) {
    if (...) map.remove(key);        // ConcurrentModificationException
}
```

实测确认抛 CME。正确写法：

```java
map.entrySet().removeIf(e -> e.getValue() == 2);          // ✅ 首选，JDK 8+
map.values().removeIf(v -> v == 2);                       // ✅ 按 value 删
map.keySet().removeIf(k -> k.startsWith("tmp"));          // ✅ 按 key 删

Iterator<Map.Entry<K,V>> it = map.entrySet().iterator();  // ✅ 需要在删除时做别的事
while (it.hasNext()) {
    if (...) it.remove();
}
```

实测 `entrySet().removeIf(e -> e.getValue() == 2)` → `{a=1, c=3}`，正确。

### 坑 4：keySet / values / entrySet 都是视图，不是拷贝

实测：

```
put 之后 keySet 自动包含新 key = [a, b, c]
keySet.remove("a") 之后原 map = {b=2, c=3}     ← 写穿到原 map 了
keySet.add("x") = UnsupportedOperationException  ← 只能删不能加
```

三个推论：

- 对 `keySet()` / `values()` 做 `remove` / `clear` 会**真的删掉 map 里的数据**
- 不能 `add`（没有 value，加不进去）
- 把 `map.keySet()` 返回给外部，等于把修改权交出去了 —— 要返回就 `Set.copyOf(map.keySet())`

### 坑 5：Collectors.toMap 的两个雷

实测：

```java
// 雷 1：key 重复直接抛异常（不是覆盖！）
list.stream().collect(Collectors.toMap(s -> s.substring(0,1), s -> s));
```

```
IllegalStateException: Duplicate key a (attempted merging values aa and ab)
```

```java
// 雷 2：value 为 null 抛 NPE（HashMap 本身是允许 null value 的）
map.entrySet().stream().collect(Collectors.toMap(Entry::getKey, Entry::getValue));
```

```
NullPointerException
```

正确写法：**永远用三参数版本指定合并策略**。

```java
Collectors.toMap(User::id, u -> u, (old, now) -> now)     // 后者覆盖前者
Collectors.toMap(User::id, u -> u, (old, now) -> old)     // 保留第一个
Collectors.toMap(User::id, u -> u, (a, b) -> a, LinkedHashMap::new)   // 还能指定 Map 类型
```

value 可能为 null 时改用 `forEach` 手工装：

```java
Map<K,V> result = new HashMap<>();
src.forEach((k, v) -> result.put(k, v));     // HashMap.put 允许 null
```

> 顺带：`Collectors.groupingBy` 默认返回 `HashMap`，**遍历顺序不确定**。
> 要稳定输出传 `LinkedHashMap::new`：
> `groupingBy(f, LinkedHashMap::new, toList())`

### 坑 6：HashMap 并发下会丢数据

```java
// 10 个线程并发 put，期望 100000 个
```

和 `ArrayList` 一样，`HashMap` 的 `put` 不是原子操作，并发下会：

- **丢数据**（两个线程同时写同一个桶，后者覆盖前者）
- **`size` 不准**
- **JDK 7 还可能形成链表环 → `get` 死循环、CPU 100%**

解法：

```java
new ConcurrentHashMap<>();                           // ✅ 首选
Collections.synchronizedMap(new HashMap<>());        // ⚠️ 方法级锁，组合操作仍不安全


package basics.MapDemo;

import java.util.*;
import java.util.function.Function;

public class HashMapRealWorldDemo {

    // ================= 模拟的 POJO 实体类 =================
    static class Employee {
        String name; String dept;
        public Employee(String name, String dept) { this.name = name; this.dept = dept; }
        @Override public String toString() { return name; }
    }
    static class User {
        Long id; String name;
        public User(Long id, String name) { this.id = id; this.name = name; }
        public Long getId() { return id; }
        public String getName() { return name; }
    }
    static class Order {
        Long orderId; Long userId; String userName;
        public Order(Long orderId, Long userId) { this.orderId = orderId; this.userId = userId; }
        public Long getUserId() { return userId; }
        public void setUserName(String userName) { this.userName = userName; }
        @Override public String toString() { return "订单{" + orderId + ", 用户=" + userName + "}"; }
    }

    // ================= 主方法 =================
    public static void main(String[] args) {

        System.out.println("========== 场景一：数据字典 / 状态码映射 ==========");
        scene1StatusMap();

        System.out.println("\n========== 场景二：数据分组 (Group By) ==========");
        scene2GroupBy();

        System.out.println("\n========== 场景三：计数统计 (词频) ==========");
        scene3Counting();

        System.out.println("\n========== 场景四：多表数据拼接 (避免循环查库) ==========");
        scene4JoinData();

        System.out.println("\n========== 场景五：消除冗长的 if-else (策略模式) ==========");
        scene5StrategyPattern();

        System.out.println("\n========== 场景六：接口动态参数的接收与返回 ==========");
        scene6DynamicParams();
    }

    // 场景 1：字典映射
    private static void scene1StatusMap() {
        // 以前可能是用 if-else 或者 switch，现在用 Map 一步到位
        Map<Integer, String> orderStatusMap = Map.of(
                1, "待支付",
                2, "已支付",
                3, "已发货"
        );
        int status = 2;
        // 注意 getOrDefault 的妙用，防止 status 传入 99 导致返回 null
        System.out.println("订单状态: " + orderStatusMap.getOrDefault(status, "未知状态"));
    }

    // 场景 2：数据分组
    private static void scene2GroupBy() {
        List<Employee> employees = Arrays.asList(
                new Employee("张三", "研发部"),
                new Employee("李四", "产品部"),
                new Employee("王五", "研发部")
        );

        Map<String, List<Employee>> deptMap = new HashMap<>();
        for (Employee emp : employees) {
            // 如果 key (部门) 不存在，就创建一个新的 List 放进去，然后 add 员工
            deptMap.computeIfAbsent(emp.dept, k -> new ArrayList<>()).add(emp);
        }
        System.out.println("按部门分组结果: " + deptMap);
    }

    // 场景 3：计数统计
    private static void scene3Counting() {
        String[] words = {"apple", "banana", "apple", "orange", "banana", "apple"};
        Map<String, Integer> wordCount = new HashMap<>();

        for (String word : words) {
            // 传统写法：wordCount.put(word, wordCount.getOrDefault(word, 0) + 1);
            // JDK 8 优雅写法 merge：
            wordCount.merge(word, 1, Integer::sum);
        }
        System.out.println("词频统计: " + wordCount); // {orange=1, banana=2, apple=3}
    }

    // 场景 4：多表拼接
    private static void scene4JoinData() {
        // 模拟从数据库查出来的订单和用户
        List<Order> orders = Arrays.asList(new Order(101L, 1L), new Order(102L, 2L), new Order(103L, 1L));
        List<User> users = Arrays.asList(new User(1L, "柠条"), new User(2L, "张三"));

        // 1. 将用户列表转成 Map，时间复杂度 O(n)
        Map<Long, User> userMap = new HashMap<>();
        for (User user : users) {
            userMap.put(user.getId(), user);
        }

        // 2. 遍历订单，通过 O(1) 的时间复杂度直接匹配用户，完全不用嵌套循环
        for (Order order : orders) {
            User user = userMap.get(order.getUserId());
            order.setUserName(user != null ? user.getName() : "未知");
        }
        System.out.println(orders);
    }

    // 场景 5：策略模式 (消除 if-else)
    private static void scene5StrategyPattern() {
        // 定义策略 Map：Key是用户类型，Value是打折逻辑 (用 Lambda 实现)
        Map<String, Function<Double, Double>> discountMap = new HashMap<>();
        discountMap.put("VIP", price -> price * 0.8);
        discountMap.put("NEW_USER", price -> price - 10);
        discountMap.put("NORMAL", price -> price);

        // 模拟业务测试
        double originalPrice = 100.0;
        String[] userTypes = {"VIP", "NEW_USER", "NORMAL", "UNKNOWN"};

        for (String type : userTypes) {
            // 1. 直接根据 Key 提取对应的计算函数
            Function<Double, Double> strategy = discountMap.get(type);
            // 2. 如果有这个策略，就执行它；如果没有（比如 UNKNOWN），就按原价
            double finalPrice = strategy != null ? strategy.apply(originalPrice) : originalPrice;
            System.out.println(type + " 用户，原价 " + originalPrice + " 折后价: " + finalPrice);
        }
    }

    // 场景 6：Controller 动态参数接收与返回
    private static void scene6DynamicParams() {
        // 模拟前端传来一个复杂的、不固定的 JSON 参数
        Map<String, Object> requestParams = new HashMap<>();
        requestParams.put("id", 1001);
        requestParams.put("name", "柠条");
        requestParams.put("isVip", true);

        System.out.println("接收到的前端参数: " + requestParams);

        // 模拟处理业务后，构建返回给前端的统一响应结构
        Map<String, Object> response = new HashMap<>();
        response.put("code", 200);
        response.put("msg", "更新成功");

        // 把处理好的数据塞进去
        Map<String, Object> data = new HashMap<>();
        data.put("userId", requestParams.get("id"));
        data.put("role", (Boolean) requestParams.get("isVip") ? "VIP用户" : "普通用户");
        response.put("data", data);

        System.out.println("返回给前端的 JSON 结构: " + response);
    }
}

```

**`ConcurrentHashMap` 也只保证单个方法原子**，组合操作要用它提供的原子方法：

```java
// ❌ 两步不原子，并发下慢查询会执行多次
if (!map.containsKey(k)) map.put(k, load(k));

// ✅ 原子，load 只会执行一次
map.computeIfAbsent(k, this::load);

map.putIfAbsent(k, v);
map.merge(k, 1, Integer::sum);
map.compute(k, (key, old) -> old == null ? 1 : old + 1);
```

> `computeIfAbsent` 的映射函数里**不要再操作同一个 map**，会死锁或抛 `IllegalStateException`。

---

## 10. JDK 8+ 必会的七个方法

这些方法能消掉大量 `if (map.containsKey(...))` 样板代码。

```java
Map<String, Integer> map = new HashMap<>();

// 1. getOrDefault —— 取不到给默认值，替代 get + 判空
int n = map.getOrDefault("k", 0);

// 2. putIfAbsent —— 不存在才放，返回旧值（存在时不覆盖）
map.putIfAbsent("k", 1);

// 3. computeIfAbsent —— 不存在才计算并放，【保证只计算一次】
Map<String, List<String>> group = new HashMap<>();
group.computeIfAbsent("key", k -> new ArrayList<>()).add("item");
// 替代了：if (!map.containsKey(k)) map.put(k, new ArrayList<>()); map.get(k).add(v);

// 4. merge —— 计数器的最佳写法
map.merge("word", 1, Integer::sum);           // 不存在放 1，存在则累加

// 5. compute —— 基于旧值算新值（可处理 null）
map.compute("k", (k, old) -> old == null ? 1 : old + 1);

// 6. forEach —— 遍历
map.forEach((k, v) -> System.out.println(k + "=" + v));

// 7. replaceAll —— 批量改 value
map.replaceAll((k, v) -> v * 2);
```

### 三个高频实战写法

```java
// 词频统计
Map<String, Integer> freq = new HashMap<>();
for (String w : words) freq.merge(w, 1, Integer::sum);

// 一对多分组（手工版）
Map<String, List<User>> byCity = new HashMap<>();
for (User u : users) byCity.computeIfAbsent(u.city(), k -> new ArrayList<>()).add(u);

// 一对多分组（Stream 版）
Map<String, List<User>> byCity2 = users.stream()
        .collect(Collectors.groupingBy(User::city));
```

### 遍历：优先 entrySet

```java
// ✅ 最优：一次拿到 key 和 value
for (Map.Entry<K,V> e : map.entrySet()) {
    e.getKey(); e.getValue();
}

// ❌ 低效：每次 get 都要重新算 hash 定位一遍
for (K key : map.keySet()) {
    V v = map.get(key);
}
```

数据量小时差别不大，但**没有任何理由选第二种写法**。

### 不可变 Map

```java
Map.of("a", 1, "b", 2)                  // 最多 10 对，不允许 null，key 重复抛异常
Map.ofEntries(Map.entry("a", 1), ...)   // 超过 10 对用这个
Map.copyOf(src)                         // 不可变拷贝
Collections.emptyMap()                  // 空 Map
```

和 `Set.of` 一样，`Map.of` 的 key 重复会**直接抛 `IllegalArgumentException`**，不是覆盖。

---

## 11. 三者互相转换

```java
// ===== List ⇄ Set =====
Set<T> set   = new HashSet<>(list);           // 去重，不保序
Set<T> keep  = new LinkedHashSet<>(list);     // 去重，保序
List<T> list = new ArrayList<>(set);

// ===== List → Map（建索引，最高频）=====
Map<Long, User> byId = users.stream()
        .collect(Collectors.toMap(User::id, u -> u, (a, b) -> a));

// ===== List → Map（分组）=====
Map<String, List<User>> byCity = users.stream()
        .collect(Collectors.groupingBy(User::city));

// ===== List → Map（分组计数）=====
Map<String, Long> cityCount = users.stream()
        .collect(Collectors.groupingBy(User::city, Collectors.counting()));

// ===== Map → List =====
List<K> keys    = new ArrayList<>(map.keySet());
List<V> values  = new ArrayList<>(map.values());
List<String> kv = map.entrySet().stream()
        .map(e -> e.getKey() + "=" + e.getValue()).toList();

// ===== Map → Set =====
Set<K> keys2 = map.keySet();                  // 视图！要独立就 Set.copyOf(...)

// ===== Map 排序（按 value 降序取 Top N）=====
List<Map.Entry<String,Integer>> top3 = map.entrySet().stream()
        .sorted(Map.Entry.<String,Integer>comparingByValue().reversed())
        .limit(3)
        .toList();

// ===== Map 反转（value 当 key）=====
Map<V, K> inverted = map.entrySet().stream()
        .collect(Collectors.toMap(Map.Entry::getValue, Map.Entry::getKey, (a, b) -> a));
```

> **"反复按 key 查找就先建 Map 索引"** 是循环里最常见的性能问题之一。
> List 篇实测：5 万条数据查 2000 次，`stream().filter` 用 512 ms，建 Map 后用 0 ms。

---

## 12. 选型速查

### 按需求选

| 需求 | 选择 |
|------|------|
| 一串数据，有顺序，可重复 | `ArrayList` |
| 去重，不关心顺序 | `HashSet` |
| 去重 + 保留插入顺序 | `LinkedHashSet` |
| 去重 + 自动排序 / 范围查询 | `TreeSet` |
| 按 key 查值 | `HashMap` |
| 按 key 查值 + 保留插入顺序 | `LinkedHashMap` |
| LRU 缓存 | `LinkedHashMap(accessOrder=true)` 或 Caffeine |
| 按 key 排序 / 范围查询 | `TreeMap` |
| 多线程读写 Map | `ConcurrentHashMap` |
| 多线程读写 Set | `ConcurrentHashMap.newKeySet()` |
| 枚举当 key | **`EnumMap`**（用数组实现，比 HashMap 快且省内存） |
| 队列 / 栈 | `ArrayDeque` |

### 时间复杂度

| 操作 | ArrayList | HashSet/HashMap | TreeSet/TreeMap | LinkedHashSet/Map |
|------|-----------|-----------------|-----------------|-------------------|
| 查找单个 | O(n) | **O(1)** | O(log n) | **O(1)** |
| 按下标 | **O(1)** | 不支持 | 不支持 | 不支持 |
| 插入 | O(1) 均摊 | **O(1)** | O(log n) | **O(1)** |
| 删除 | O(n) | **O(1)** | O(log n) | **O(1)** |
| 遍历 | O(n) | O(n) | O(n) | O(n) |
| 有序遍历 | 需先排序 | 需先排序 | **天然有序** | 插入序 |

### 五个"不要"

| 不要 | 改用 |
|------|------|
| `Hashtable` | `ConcurrentHashMap` |
| `Vector` / `Stack` | `ArrayList` / `ArrayDeque` |
| 可变对象当 key / Set 元素 | `record` / `String` / `Long` / `enum` |
| `get() != null` 判断存在 | `containsKey()` |
| 两参数 `Collectors.toMap` | 三参数版本（指定合并策略） |

---

## 13. 分级面试要点

### 初级：会用

1. **三者分工**：List 有序可重复有下标；Set 去重；Map 键值对。`Map` 不继承 `Collection`
2. **`HashSet` 怎么去重**：靠 `hashCode` 定桶 + `equals` 比较。不重写这两个方法，去重失效
3. **重写 `equals` 必须同时重写 `hashCode`**，而且用同一组字段
4. **三种 Set/Map 的顺序**：`Hash` 无序、`Linked` 插入序、`Tree` 排序
5. **遍历 Map 用 `entrySet`**，不要 `keySet` + `get`
6. **遍历中删除用 `removeIf` 或 `Iterator.remove`**，直接 `map.remove` 抛 CME
7. **null 支持**：`HashMap` 允许一个 null key；`TreeMap` / `ConcurrentHashMap` 都不允许

### 中级：会设计

1. **`HashMap` 的默认容量 16、负载因子 0.75、扩容翻倍**，容量永远是 2 的幂
2. **为什么容量是 2 的幂**：`(n-1) & hash` 要等价于取模，且要让低位均匀分布
3. **`hash()` 为什么异或高 16 位**：定位只用低位，高位信息会被丢弃
4. **key 必须不可变** —— 改了字段后元素变成"查不到也删不掉"的幽灵（本文实测）
5. **`TreeSet` 判重用 `compareTo` 不用 `equals`** —— 两者不一致会导致静默丢数据（本文实测）
6. **`keySet` / `values` / `entrySet` 是视图**，删它们会写穿到原 map
7. **`Collectors.toMap` 必须用三参数版本**，两参数版遇重复 key 抛异常、遇 null value 抛 NPE
8. **`ConcurrentHashMap` 为什么不允许 null**：并发下无法区分"不存在"和"值为 null"
9. **用 `computeIfAbsent` 替代 `containsKey` + `put`**，前者原子且只计算一次
10. **`LinkedHashMap` + `accessOrder` + `removeEldestEntry` = LRU**（手写题）

### 高级：懂机制

1. **链表转红黑树的真实条件**：桶内已有 8 个节点、插入第 9 个时触发，**且容量必须 ≥ 64**
   （容量不足时先扩容而不树化）。退化阈值是 6，留缓冲避免震荡
2. **为什么阈值选 8**：泊松分布下单桶 8 个元素的概率约六千万分之一，
   红黑树是兜底机制而非常规路径
3. **JDK 8 扩容不重算 hash**：用 `(e.hash & oldCap)` 判断新增位，
   元素要么留在原位、要么移到"原位 + 旧容量"，链表拆成高低位两条整体搬移
4. **JDK 7 头插法 + 并发扩容 → 链表成环 → `get` 死循环 CPU 100%**；
   JDK 8 改尾插法解决成环，但**依然不是线程安全的**（仍会丢数据）
5. **`ConcurrentHashMap` 的演进**：JDK 7 分段锁（Segment，16 段）→
   JDK 8 CAS + `synchronized` 锁单个桶，粒度更细；`size()` 用 `baseCount` + `CounterCell` 分散计数
6. **负载因子 0.75 的权衡**：调大增加冲突，调小浪费空间且频繁扩容
7. **`EnumMap` / `IdentityHashMap` / `WeakHashMap` 的适用场景**：
   枚举 key（数组实现）、按引用相等判断、key 可被 GC 回收的缓存
8. **为什么不要用 `Collections.synchronizedMap`**：方法级锁挡不住组合操作，
   而且遍历需要调用方自己加锁

---

## 14. 常见误区

**1. `HashSet` 的遍历顺序是随机的**

不是随机，是由 `hash` 值决定的**确定**顺序（同样输入每次运行一样）。
但它**不保证**任何顺序，换 JDK 版本或改变元素就可能变，所以不能依赖。

**2. 只重写 `equals` 就能去重**

不行。`hashCode` 不同会落到不同的桶，`equals` 根本不会被调用。实测 size = 2。

**3. `TreeSet` 用 `equals` 判重**

用 `compareTo`。实测两个 `equals` 为 `false` 但 `compareTo` 为 0 的对象，
`HashSet` 存了 2 个，`TreeSet` 只存 1 个。

**4. 链表长度到 8 就转红黑树**

不准确。实测桶内 8 个仍是链表，**插入第 9 个才树化**，而且**容量不足 64 时只扩容不树化**。

**5. `HashMap` 扩容是 1.5 倍**

是 **2 倍**（`ArrayList` 才是 1.5 倍）。实测 16 → 32，阈值 12 → 24。

**6. `new HashMap<>(100)` 容量就是 100**

是 **128**（向上取整到 2 的幂）。而且阈值是 96，放到第 97 个就扩容了 ——
想装 100 个不扩容要传 `(int)(100/0.75)+1`。

**7. JDK 8 的 `HashMap` 线程安全了**

没有。尾插法只解决了"链表成环"，并发 `put` 依然丢数据、`size` 不准。

**8. `ConcurrentHashMap` 的所有操作都是原子的**

只有单个方法是。`if (!map.containsKey(k)) map.put(k, v)` 这种组合操作照样出错，
要用 `putIfAbsent` / `computeIfAbsent` / `merge`。

**9. `map.get(k) != null` 等于 key 存在**

`HashMap` 允许 null value。实测 `put("k", null)` 后 `get("k") != null` 是 `false`，
但 `containsKey("k")` 是 `true`。

**10. `keySet()` 返回的是拷贝**

是视图。`keySet().remove(x)` 会真的从 map 里删掉，`keySet().clear()` 会清空整个 map。

**11. `Collectors.toMap` 遇到重复 key 会覆盖**

直接抛 `IllegalStateException`。实测报错信息：`Duplicate key a (attempted merging values aa and ab)`。

**12. `Set.of("A", "A")` 会自动去重**

抛 `IllegalArgumentException: duplicate element: A`。`Map.of` 的重复 key 同理。

**13. Map 可以直接用增强 for 遍历**

不行，`Map` 不继承 `Collection`、没有 `iterator()`。必须先取 `entrySet()` / `keySet()` / `values()`。

**14. 可变对象可以当 key，只要不改 `equals` 用到的字段就行**

对，但这个约束靠人记是不可靠的。**直接用 `record` 或 `String`**，从机制上杜绝。

---

## 附：实测环境与相关文档

| 项 | 值 |
|---|---|
| JDK | OpenJDK 21.0.11 |
| 系统 | macOS，12 核 |

本文标注"实测"的输出都来自实际运行，包括反射读取 `HashMap` 的 `table.length` / `threshold` /
节点类型。要自己验证内部字段需要加参数：

```bash
java --add-opens java.base/java.util=ALL-UNNAMED YourProbe
```

**稳定的结论**：容量序列（16→32→64）、阈值（12→24）、树化条件（8 个 + 第 9 个插入 + 容量 ≥ 64）、
各实现的 null 支持、异常类型、`HashSet` 内部是 `HashMap`。

**不稳定的**：`HashSet` / `HashMap` 的具体遍历顺序（换 JDK 版本可能变），各种耗时数字。

### 相关文档

- [Java 基础之 List 集合](Java基础之List集合.md) —— List 的实现、六个坑、排序查找
- [Java 基础之 Object 类](Java基础之Object类.md) —— `equals` / `hashCode` 的正确重写方式（本文的前置知识）
- [Java 基础之多线程](Java基础之多线程.md) —— 第 16 节并发集合、`ConcurrentHashMap` 的用法
- [Java 基础之包装类](Java基础之包装类.md) —— `Integer` 缓存池、`Integer` 和 `Long` 的 `equals` 陷阱
