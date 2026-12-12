// 2026-12-08

# Java 基础之泛型

> 由浅入深四步走：**先会写**（泛型类、泛型方法）→ **再会读**（`extends` / `super` / `?`）
> → **懂底层**（类型擦除和它带来的全部限制）→ **能用在项目里**（三个常用模式）。
>
> 文中所有输出和编译错误都在 **JDK 21.0.11 / macOS** 上实际跑过，包括 `javac` 的原始报错信息。
> 一句话概括：**泛型是写给编译器看的，运行时它就不在了。**

---

## 目录

**第一部分：先会写**

1. [为什么需要泛型](#1-为什么需要泛型)
2. [泛型类：自己写一个 Box](#2-泛型类自己写一个-box)
3. [泛型方法](#3-泛型方法)
4. [类型参数的命名约定](#4-类型参数的命名约定)
5. [类型推断：菱形与 var](#5-类型推断菱形与-var)

**第二部分：再会读**

6. [有界类型参数 extends](#6-有界类型参数-extends)
7. [泛型是不变的](#7-泛型是不变的)
8. [通配符与 PECS](#8-通配符与-pecs)
9. [`List<?>`、`List<Object>`、裸类型 `List`](#9-listlistobject裸类型-list)

**第三部分：懂底层**

10. [类型擦除](#10-类型擦除)
11. [擦除带来的九条限制](#11-擦除带来的九条限制)
12. [泛型与数组](#12-泛型与数组)

**第四部分：用起来**

13. [三个常用模式](#13-三个常用模式)
14. [六个容易踩的坑](#14-六个容易踩的坑)
15. [速查表](#15-速查表)
16. [最后十条](#16-最后十条)

---

# 第一部分：先会写

## 1. 为什么需要泛型

JDK 1.4 之前没有泛型，集合里什么都能放：

```java
List raw = new ArrayList();
raw.add("字符串");
raw.add(123);                      // 编译器不管
String s = (String) raw.get(1);    // 运行时 ClassCastException
```

两个问题：**取值要强转**，而且**类型错误要等到运行时才暴露**。

泛型把这两件事都解决了：

```java
List<String> list = new ArrayList<>();
list.add("字符串");
list.add(123);            // 编译期就报错
String s = list.get(0);   // 不用强转
```

**泛型的收益就这两条：**

1. 类型错误从**运行时**提前到**编译期**
2. 取值不用强转，代码干净

多出来的那点语法成本，换的是这两样。

### 一个要先建立的认知

泛型是**编译期**的东西。编译器拿它做检查，检查完就把类型信息擦掉，
运行时的 `ArrayList` 和 1.4 时代那个什么都能放的 `ArrayList` 是同一个类。实测：

```java
List<String> ls = new ArrayList<>();
List<Integer> li = new ArrayList<>();
System.out.println(ls.getClass().getName());   // java.util.ArrayList
System.out.println(li.getClass().getName());   // java.util.ArrayList
System.out.println(ls.getClass() == li.getClass());   // true
```

第 10 节会详细讲这件事，以及它带来的一长串限制。先记住结论：
**泛型是写给编译器看的保障，不是运行时的保障。**

---

## 2. 泛型类：自己写一个 Box

### 从"只能装 String"到"能装任何东西"

先看不用泛型怎么写一个容器。装 `String` 的：

```java
class StringBox {
    private String value;
    void set(String v) { this.value = v; }
    String get() { return value; }
}
```

要再装 `Integer`，只能复制一份改个名——`IntegerBox`、`UserBox`、`OrderBox`……

那用 `Object` 呢？

```java
class ObjectBox {
    private Object value;
    void set(Object v) { this.value = v; }
    Object get() { return value; }
}

ObjectBox box = new ObjectBox();
box.set("张三");
String s = (String) box.get();      // 每次取都要强转
box.set(123);                        // 而且谁都能往里放别的类型
Integer i = (Integer) box.get();     // 下一个人拿错类型就 ClassCastException
```

能复用，但把类型检查的责任丢给了使用者。泛型就是为这个场景设计的：

```java
class Box<T> {
    private T value;
    void set(T v) { this.value = v; }
    T get() { return value; }
}
```

`<T>` 是**类型参数**，相当于"类型的占位符"。用的时候再告诉它 T 是什么：

```java
Box<String> box = new Box<>();
box.set("张三");
String s = box.get();        // 不用强转
box.set(123);                // 编译错误
```

**`Box<String>` 和 `Box<Integer>` 在编译器眼里是两个不同的类型**，各自只认自己那种元素。

### 多个类型参数

```java
class Pair<A, B> {
    private final A first;
    private final B second;

    Pair(A first, B second) { this.first = first; this.second = second; }

    A first() { return first; }
    B second() { return second; }
}
```

```java
Pair<String, Integer> p = new Pair<>("张三", 20);
System.out.println(p.first() + " " + p.second());   // 张三 20
```

实测输出：

```
(张三, 20) first=张三 second=20
```

### 泛型接口

```java
interface Repo<T, ID> {
    Optional<T> findById(ID id);
    List<T> findAll();
}
```

实现时有两种选择。**一、直接定死类型实参：**

```java
class UserRepo implements Repo<User, Long> {
    public Optional<User> findById(Long id) { ... }     // 参数和返回值都是具体类型了
    public List<User> findAll() { ... }
}
```

**二、继续往上传，自己也是泛型类：**

```java
class MemoryRepo<T, ID> implements Repo<T, ID> {
    private final Map<ID, T> store = new LinkedHashMap<>();
    ...
}
```

Spring Data JPA 的 `JpaRepository<T, ID>`、MyBatis-Plus 的 `BaseMapper<T>` 都是第一种用法：
框架定义泛型接口，你在实现时填上自己的实体类。

### 泛型类的三个注意点

**一、类型参数不能是基本类型。**

```java
List<int> list;            // 编译错误
```

真实报错：

```
错误: 意外的类型
    void g() { List<int> l = null; }
                    ^
  需要: 引用
  找到:    int
```

只能用包装类 `List<Integer>`。这是泛型擦除的直接后果——擦除后类型参数变成 `Object`，
而基本类型不是 `Object` 的子类。

**二、静态成员不能用类的类型参数。**

```java
class Box<T> {
    static T value;              // 编译错误
    static T get() { ... }       // 编译错误
}
```

真实报错：

```
错误: 无法从静态上下文中引用非静态 类型变量 T
```

原因：`T` 属于**实例**，而静态成员属于**类**，在 `Box<String>` 和 `Box<Integer>`
之间是共享的，没法确定是哪个 T。实测静态字段确实被所有 T 共享：

```java
class Counter<T> { static int count; }

Counter.count = 10;
// Counter<String> 和 Counter<Integer> 看到的都是同一个 count = 10
```

静态方法想用泛型是可以的，但要自己声明类型参数（见第 3 节）。

**三、不能 `new T()`、不能 `new T[10]`。** 第 11 节统一讲。

---

## 3. 泛型方法

类型参数不光能加在类上，也能加在**单个方法**上。

```java
static <T> List<T> listOf(T... items) {
    return new ArrayList<>(Arrays.asList(items));
}
```

注意 `<T>` 的位置：**在返回值类型之前**。这是泛型方法的标志。

```java
static <T> void print(T t)            // 泛型方法
static List<T> get()                  // 不是泛型方法，T 必须来自所在的类
```

调用时一般不用显式写类型，编译器从参数推断：

```java
List<String> a = listOf("A", "B", "C");       // T 推断为 String
List<Integer> b = listOf(1, 2, 3);            // T 推断为 Integer
```

推不出来时才手动指定（很少见）：

```java
List<Object> c = G2.<Object>listOf("A", 1);
```

### 两个类型参数的泛型方法

```java
static <T, R> List<R> map(List<T> src, Function<? super T, ? extends R> fn) {
    List<R> out = new ArrayList<>(src.size());
    for (T t : src) {
        out.add(fn.apply(t));
    }
    return out;
}
```

```java
map(List.of(1, 2, 3), i -> "第" + i + "项");
```

实测输出：

```
[第1项, 第2项, 第3项]
```

函数参数那里为什么要写 `? super T` 和 `? extends R`，第 8 节讲。

### 泛型类里的泛型方法

两者可以共存，各自的类型参数互不干扰：

```java
class Pair<A, B> {
    private final A first;
    private final B second;

    // <C> 是这个方法自己的类型参数，和 A、B 无关
    <C> Pair<A, C> withSecond(C c) {
        return new Pair<>(first, c);
    }
}
```

```java
Pair<String, Integer> p = new Pair<>("张三", 20);
Pair<String, Double> q = p.withSecond(3.14);     // (张三, 3.14)
```

### 什么时候用泛型方法，什么时候用泛型类

| | 用泛型类 | 用泛型方法 |
|---|---|---|
| 类型参数的作用范围 | 整个类的多个成员要用同一个 T | 只有这一个方法要用 |
| 典型例子 | `List<E>`、`Box<T>`、`Repo<T, ID>` | `Collections.sort`、`Arrays.asList` |

一条简单的判断：**类型参数只出现在一个方法的签名里，就该是泛型方法。**
静态工具方法只能这么写（静态成员用不了类的类型参数）。

---

## 4. 类型参数的命名约定

单个大写字母，这是全 Java 生态的惯例：

| 字母 | 含义 | 来处 |
|---|---|---|
| `T` | Type，最通用的"某个类型" | `Box<T>` |
| `E` | Element，集合里的元素 | `List<E>`、`Set<E>` |
| `K` / `V` | Key / Value | `Map<K, V>` |
| `R` | Result / Return，返回值类型 | `Function<T, R>` |
| `U` / `S` | 第二、第三个类型，没有特别含义 | `Optional.map` 里的 `U` |
| `ID` | 标识符类型（不是单字母，但很常见） | `Repo<T, ID>` |

不要写成 `class Box<MyType>`——能编译，但读代码的人会先以为 `MyType` 是一个真实的类。

---

## 5. 类型推断：菱形与 var

### 菱形语法 `<>`

JDK 7 之前右边要把类型实参再写一遍：

```java
Map<String, List<Integer>> map = new HashMap<String, List<Integer>>();
```

JDK 7 之后右边留空，编译器从左边推断：

```java
Map<String, List<Integer>> map = new HashMap<>();
```

**`<>` 不能省掉。** 写成 `new HashMap()` 是裸类型，会丢掉所有泛型检查，
编译器给 `unchecked` 警告（第 9 节）。

### var（JDK 10+）

```java
var list = new ArrayList<String>();      // 推断为 ArrayList<String>
var map = new HashMap<String, Integer>();
```

`var` 和 `<>` **不能一起用**：

```java
var list = new ArrayList<>();      // 推断成 ArrayList<Object>，等于白写泛型
```

两边都省了，编译器无从推断，只能退到 `Object`。要用 `var` 就在右边写全类型实参。

### 推断能做到什么程度

```java
// 从方法参数推断
List<String> a = listOf("A", "B");

// 从返回值的目标类型推断（JDK 8 起）
List<String> b = Collections.emptyList();

// 嵌套推断
Map<String, List<String>> c = new HashMap<>();
c.computeIfAbsent("k", k -> new ArrayList<>()).add("v");
```

推断失败时的表现通常是"推成了 `Object`"，然后在后面某一行报一个看起来莫名其妙的类型错误。
遇到这种情况就把类型实参显式写出来。

---

# 第二部分：再会读

前面都是"我自己写泛型"。这部分是"看懂别人写的泛型签名"，
也是读 JDK 源码和框架 API 时真正用得上的部分。

## 6. 有界类型参数 extends

### 问题：T 上什么方法都调不了

```java
static <T> T max(List<T> list) {
    T best = list.get(0);
    for (T t : list) {
        if (t.compareTo(best) > 0) { ... }    // 编译错误：T 上没有 compareTo
        best = t;
    }
    return best;
}
```

编译器只知道 `T` 是某个引用类型，也就是 `Object`，所以只能调 `Object` 的方法
（`toString`、`equals`、`hashCode` 那几个）。

### 解法：给 T 加一个上界

```java
static <T extends Comparable<T>> T max(List<T> list) {
    T best = list.get(0);
    for (T t : list) {
        if (t.compareTo(best) > 0) best = t;
    }
    return best;
}
```

`<T extends Comparable<T>>` 读作"T 必须是实现了 `Comparable<T>` 的类型"。
加了上界之后：

- **方法内部**可以调 `Comparable` 的方法
- **调用方**传不满足条件的类型会编译报错

```java
max(List.of(3, 9, 5));                        // 9
max(List.of("pear", "apple", "banana"));      // pear
```

> `extends` 在这里对接口也用 `extends`，不是 `implements`。
> 它的含义是"是……的子类型"，不区分类和接口。

### 多重边界

```java
static <T extends Comparable<T> & Named> String describe(T t) {
    return t.name();          // Named 的方法
}
```

用 `&` 连接，**类必须放在第一位**，后面跟接口，个数不限。

### 递归上界：`<T extends Comparable<? super T>>`

JDK 里真正的签名长这样：

```java
public static <T extends Comparable<? super T>> T max(Collection<? extends T> coll)
```

为什么不是 `Comparable<T>` 而是 `Comparable<? super T>`？
因为比较逻辑可能定义在父类上：

```java
class Animal implements Comparable<Animal> { ... }
class Dog extends Animal { }          // Dog 实现的是 Comparable<Animal>，不是 Comparable<Dog>
```

`Dog extends Comparable<Dog>` 不成立，`Dog extends Comparable<? super Dog>` 成立
（因为 `Animal` 是 `Dog` 的父类）。所以写 `? super T` 才能接受 `List<Dog>`。

**这个签名不用背，但要能读懂**——JDK 和各种框架里到处都是这种写法。

### extends 上界 vs 通配符上界

容易混的两个写法：

```java
<T extends Number> void a(List<T> list)      // 类型参数有上界，T 是一个确定的类型
void b(List<? extends Number> list)          // 通配符，元素类型未知但是 Number 的子类型
```

区别在于**能不能写入**，以及**多个参数之间能不能关联**：

```java
<T extends Number> void copy(List<T> from, List<T> to)   // 强制两个 List 元素类型相同
void copy(List<? extends Number> a, List<? extends Number> b)   // 两个可以不同
```

需要在签名里"把多处的类型绑在一起"，或者需要往集合里写，就用类型参数；
只是接收一个只读集合，用通配符更简洁。

---

## 7. 泛型是不变的

这是泛型最反直觉的一条规则。

```java
List<Object> l = new ArrayList<String>();   // 编译错误
```

真实报错：

```
错误: 不兼容的类型: ArrayList<String>无法转换为List<Object>
```

虽然 `String` 是 `Object` 的子类，但 **`List<String>` 和 `List<Object>` 之间没有任何继承关系**。
这叫泛型的**不变性**（invariant）。

### 为什么这么设计

假设允许：

```java
List<String> strings = new ArrayList<>();
List<Object> objects = strings;      // 假设这行合法
objects.add(123);                    // Integer 是 Object，合法
String s = strings.get(0);           // 取出来却是 Integer -> 崩
```

一旦允许协变，`strings` 这个 `List<String>` 里就能被塞进任何东西，泛型的保障全部失效。
所以编译器在第二行就拦住了。

### 对比：数组的协变是个设计缺陷

数组恰恰允许这种赋值：

```java
String[] arr = {"A", "B"};
Object[] objs = arr;                 // 合法，数组是协变的
objs[0] = 123;                       // 编译通过
```

实测结果：

```
objs[0] = 123 -> ArrayStoreException: java.lang.Integer
```

**编译期放过去，运行时才炸。** 为了堵这个洞，
JVM 在每次数组写入时都要做一次元素类型检查，这是实打实的运行时开销。

泛型选了另一条路：编译期就不让你写出这种代码，代价是需要通配符来恢复灵活性。

| | 数组 | 泛型 |
|---|---|---|
| 子类型关系 | 协变（`String[]` 是 `Object[]` 的子类型） | 不变 |
| 错误何时暴露 | 运行时 `ArrayStoreException` | 编译期 |
| 运行时是否带类型信息 | 带 | 不带（擦除） |

**这两套规则正好相反，所以"不要混用数组和泛型"**（第 12 节）。

---

## 8. 通配符与 PECS

不变性带来一个实际问题：

```java
static double sum(List<Number> list) { ... }

sum(List.of(1, 2, 3));        // 编译错误：List<Integer> 不是 List<Number>
```

这个方法明明只是把元素当 `Number` 读一下，却只能接收 `List<Number>`。
通配符 `?` 就是来解决这个的。

### `? extends T`：能读，不能写

```java
static double sum(List<? extends Number> list) {
    double s = 0;
    for (Number n : list) {       // 读：安全，取出来一定是 Number
        s += n.doubleValue();
    }
    // list.add(1);               // 写：编译错误
    return s;
}
```

实测：

```
sum(List<Integer>) = 6.0
sum(List<Double>)  = 4.0
```

**为什么不能 add**：编译器只知道"元素是 `Number` 的某个子类"，不知道具体是哪个。
实参可能是 `List<Double>`，往里塞 `Integer` 就破坏了它。真实报错：

```
错误: 不兼容的类型: int无法转换为CAP#1
    void b(List<? extends Number> list) { list.add(1); }
                                                   ^
  其中, CAP#1是新类型变量:
    CAP#1从? extends Number的捕获扩展Number
```

`CAP#1` 是编译器给这个"未知但确定存在的类型"起的名字，叫**捕获转换**。
看到报错里出现 `CAP#` 就知道是通配符写入的问题。

唯一能传给 `add` 的是 `null`——因为 `null` 属于任何类型。

### `? super T`：能写，读出来只是 Object

```java
static void fill(List<? super Integer> dest) {
    for (int i = 1; i <= 3; i++) {
        dest.add(i);               // 写：安全
    }
    // Integer x = dest.get(0);    // 读：编译错误
    Object o = dest.get(0);        // 只能读成 Object
}
```

```java
List<Number> numbers = new ArrayList<>();
fill(numbers);                     // [1, 2, 3]
List<Object> objects = new ArrayList<>();
fill(objects);                     // 也行
```

写是安全的：不管实参是 `List<Number>` 还是 `List<Object>`，`Integer` 都放得进去。
读只能当 `Object`，因为实参可能是 `List<Object>`，里面装的不一定是 `Integer`。真实报错：

```
错误: 不兼容的类型: CAP#1无法转换为Integer
  其中, CAP#1是新类型变量:
    CAP#1从? super Integer的捕获扩展Object 超 Integer
```

### 口诀：PECS

**Producer Extends, Consumer Super.**

- 这个集合**给我提供数据**（生产者）→ `? extends`
- 这个集合**接收我写入**（消费者）→ `? super`

一张表记住：

| 写法 | 读 | 写 | 用在哪 |
|---|---|---|---|
| `List<? extends T>` | 能，得到 `T` | 不能（只能 `add(null)`） | 入参是只读的数据源 |
| `List<? super T>` | 只能得到 `Object` | 能 `add(T)` | 入参是写入的目标 |
| `List<T>` | 能 | 能 | 既读又写，或要绑定多处类型 |

### JDK 自己就是这么用的

```java
boolean addAll(Collection<? extends E> c)
// c 是数据来源（生产者），所以 extends

static <T> void copy(List<? super T> dest, List<? extends T> src)
// dest 接收数据用 super，src 提供数据用 extends
```

`addAll` 因为用了 `extends`，才能这样调：

```java
List<Number> target = new ArrayList<>();
target.addAll(List.of(1, 2));        // List<Integer>
target.addAll(List.of(1.5, 2.5));    // List<Double>
```

实测结果 `[1, 2, 1.5, 2.5]`。如果签名写成 `addAll(Collection<E> c)`，这两行都会编译失败。

函数式接口也一样，`Function<? super T, ? extends R>` 是标准写法：

```java
static <T, R> List<R> map(List<T> src, Function<? super T, ? extends R> fn)
```

`fn` 消费 `T`（所以 `super`）、生产 `R`（所以 `extends`），
这样 `Function<Object, String>` 也能传给 `map(List<Integer>, ...)`。

### 一条实用建议

**自己写方法时，入参能用通配符就用。** 返回值不要用通配符——
调用方拿到 `List<? extends Foo>` 会很难用（不能往里写、赋值要绕）。

```java
void process(List<? extends Order> orders)       // 好
List<? extends Order> load()                     // 差，改成 List<Order>
```

---

## 9. `List<?>`、`List<Object>`、裸类型 `List`

三个看起来差不多的写法，差别很大：

| 写法 | 能接收什么 | 能 add 吗 | 有类型检查吗 |
|---|---|---|---|
| `List<Object>` | 只能是 `List<Object>` | 能 add 任何对象 | 有 |
| `List<?>` | **任何 List** | 只能 add `null` | 有 |
| `List`（裸类型） | 任何 List | 能 add 任何东西 | **没有** |

要写一个能接收任意 List 的只读方法，用 `List<?>`：

```java
static void printAny(List<?> list) {
    System.out.println("size=" + list.size() + " 内容=" + list);
    // list.add("x");       // 编译错误
}

printAny(List.of("A", "B"));
printAny(List.of(1, 2, 3));
```

`List<?>` 上能调 `size()` / `isEmpty()` / `contains(x)` / `get(i)`（静态类型是 `Object`），
不能调 `add(x)`。它等价于 `List<? extends Object>`。

### 裸类型：唯一的作用是制造 bug

```java
List<String> strings = new ArrayList<>();
List raw = strings;              // 裸类型
raw.add(123);                    // 只有一个警告，塞进去了
String s = strings.get(0);       // 这里才炸
```

实测：

```
往 List<String> 里塞了 Integer：[123]，size=1
get(0) 时才炸：ClassCastException: class java.lang.Integer cannot be cast to class java.lang.String
```

编译时的警告：

```
警告: [unchecked] 对作为原始类型List的成员的add(E)的调用未经过检查
```

这段代码说明两件事：

1. **泛型只是编译期的保障。** 绕过编译器，运行时没人拦着你
2. **编译器在 `get` 的位置悄悄插入了强转。** `ClassCastException`
   报在一个根本没写强转的地方，这就是为什么它难查

**裸类型只为兼容 JDK 1.4 的老代码存在，新代码里不要出现。**
把 `unchecked` 警告当错误处理：`javac -Xlint:unchecked`，Maven 里加
`<compilerArgs><arg>-Xlint:unchecked</arg></compilerArgs>`。

---

# 第三部分：懂底层

## 10. 类型擦除

### 擦成什么样

编译器检查完类型之后，把泛型信息擦掉：

| 源码 | 擦除后 |
|---|---|
| `List<String>` | `List` |
| `Box<T>` 里的 `T` | `Object` |
| `Box<T extends Number>` 里的 `T` | `Number`（擦到上界） |
| `<T extends Comparable<T> & Named>` | `Comparable`（第一个边界） |

所以：

```java
class Box<T> {              // 编译后等价于
    private T value;        // private Object value;
    T get() { ... }         // Object get() { ... }
}
```

实测验证（第 1 节那段）：`List<String>` 和 `List<Integer>` 的 `getClass()` 完全相同。

### 擦除后代码还能跑，靠编译器插入的强转

```java
List<String> list = new ArrayList<>();
list.add("A");
String s = list.get(0);
```

擦除后实际执行的是：

```java
List list = new ArrayList();
list.add("A");
String s = (String) list.get(0);     // 强转是编译器加的
```

所以泛型有时被说成"语法糖"。这个说法不完全准确——它还带来了真实的编译期检查，
但"运行时不存在"这部分是对的。

### 桥方法：擦除留下的补丁

擦除会制造一个问题。看这段：

```java
class Box<T> {
    void set(T v) { ... }               // 擦除后是 set(Object)
}

class StringBox extends Box<String> {
    @Override void set(String v) { ... }   // 这是 set(String)
}
```

子类的 `set(String)` 和父类擦除后的 `set(Object)` 签名不同，
按 JVM 的规则这是**重载**而不是重写——多态就断了。

编译器的解法是在子类里**合成一个桥方法**：

```java
void set(Object v) {        // 编译器生成的
    set((String) v);        // 转发给真正的实现
}
```

实测用反射把 `StringBox` 的方法全列出来：

```
set([class java.lang.String]) bridge=false synthetic=false
set([class java.lang.Object]) bridge=true  synthetic=true
```

确实多了一个 `bridge=true` 的方法。平时不用关心它，但两种情况会碰到：

- 用反射遍历方法时会多出一些 `isBridge()` 为 `true` 的，要过滤掉
- 栈轨迹里偶尔出现签名对不上的同名方法

### 什么信息被保留了

擦除擦的是**字节码指令里的类型**，但**声明处的泛型签名留在了 class 文件的元数据里**，
反射能读到。实测：

```java
class UserRepo implements Repo<String, Long> { ... }
class Holder { List<String> list; }
```

```
UserRepo.findById 参数 = [class java.lang.Long]
UserRepo 的泛型父接口 = [Repo<java.lang.String, java.lang.Long>]
字段声明类型 = java.util.List<java.lang.String>
```

所以**类、方法签名、字段、父类/父接口上的泛型实参都能通过反射拿到**，
拿不到的是"某个具体对象实例的类型实参"——`new ArrayList<String>()` 创建出来的那个对象，
它自己不知道自己是 `String` 的。

Jackson、Spring、MyBatis 能把 JSON 反序列化成 `List<User>`，靠的就是从**声明处**
（字段、方法返回值）读出泛型实参。这也是第 14 节那个 `TypeRef` 技巧的原理。

---

## 11. 擦除带来的九条限制

下面每条都附真实的 `javac` 报错，照着写一遍就不会忘。

### 1. 类型参数不能是基本类型

```java
List<int> list;
```

```
错误: 意外的类型
  需要: 引用
  找到:    int
```

用 `List<Integer>`。代价是装箱——百万级的数值计算要用 `int[]`。

### 2. 不能 `new T()`

```java
T create() { return new T(); }
```

```
错误: 意外的类型
  需要: 类
  找到:    类型参数T
```

擦除后 `T` 是 `Object`，`new Object()` 显然不是你要的。
绕法是把"怎么创建"也传进来：

```java
T create(Supplier<T> factory) { return factory.get(); }
create(ArrayList::new);

// 或者传 Class 对象
T create(Class<T> clazz) throws Exception {
    return clazz.getDeclaredConstructor().newInstance();
}
```

`Class<T>` 这种"把类型信息当参数传进来"的做法叫**类型令牌**（type token），
JDK 里 `EnumSet.noneOf(Class<E>)`、`List.toArray(T[])` 都是这个思路。

### 3. 不能 `new T[10]`

```java
T[] toArray() { return new T[10]; }
```

```
错误: 创建泛型数组
```

正确做法是让调用方把数组传进来——这就是 `List.toArray(T[]::new)` 的来历（第 12 节）。

### 4. 不能创建参数化类型的数组

```java
List<String>[] arr = new List<String>[10];
```

```
错误: 创建泛型数组
```

### 5. 不能用 `instanceof` 判断具体泛型

```java
if (o instanceof List<String>) { }
```

```
错误: Object 无法安全地转换为 List<String>
```

只能判断到 `List<?>`：

```java
if (o instanceof List<?> list) {       // JDK 16+ 的模式匹配
    System.out.println(list.size());
}
```

运行时根本没有"`List<String>`"这个类型，所以这个判断无从执行。

### 6. 重载不能只靠泛型参数区分

```java
void f(List<String> l) { }
void f(List<Integer> l) { }
```

```
错误: 名称冲突: f(List<Integer>)和f(List<String>)具有相同疑符
```

擦除后两个都是 `f(List)`。改名或者改参数个数。

### 7. 静态成员不能用类的类型参数

```java
class Box<T> {
    static T value;
}
```

```
错误: 无法从静态上下文中引用非静态 类型变量 T
```

静态方法要用泛型就自己声明：`static <T> void f(T t)`。

### 8. 类型参数不能用在 catch 里

```java
try { } catch (T t) { }
```

```
错误: 意外的类型
  需要: 类
  找到:    类型参数T
```

异常的匹配发生在运行时，擦除后没法区分。
一个泛型类也不能继承 `Throwable`（`class MyEx<T> extends Exception` 是非法的）。

### 9. 一个类不能同时实现同一接口的两种参数化

```java
class A implements Comparable<String>, Comparable<Integer> { }   // 非法
```

擦除后都是 `Comparable`，无法区分。

### 速查

| 限制 | 替代做法 |
|---|---|
| `List<int>` | `List<Integer>`，或基本类型数组 |
| `new T()` | 传 `Supplier<T>` 或 `Class<T>` |
| `new T[n]` | 传 `T[]` 或 `IntFunction<T[]>`（`String[]::new`） |
| `instanceof List<String>` | `instanceof List<?>` |
| 靠泛型重载 | 改方法名 |
| `static T` | 给静态方法自己加 `<T>` |
| `catch (T t)` | 捕获具体异常类型 |

---

## 12. 泛型与数组

第 7 节说过，数组协变、泛型不变，两套规则相反。所以**不要混用**。

### 为什么 `new T[n]` 被禁掉

假设允许：

```java
T[] arr = new T[10];          // 假设合法，擦除后实际是 new Object[10]
String[] strings = (String[]) arr;    // ClassCastException
```

擦除后创建出来的是 `Object[]`，它不是 `String[]`，类型会在某个意想不到的地方崩掉。
编译器直接禁止，比运行时崩要好。

### 正确做法：让调用方提供数组

```java
<T> T[] toArray(List<T> list, IntFunction<T[]> factory) {
    T[] arr = factory.apply(list.size());
    for (int i = 0; i < list.size(); i++) arr[i] = list.get(i);
    return arr;
}

String[] a = toArray(list, String[]::new);
```

`List.toArray` 就是这个设计：

```java
String[] a = list.toArray(String[]::new);      // JDK 11+，推荐
String[] b = list.toArray(new String[0]);      // 经典写法
String[] c = (String[]) list.toArray();        // ClassCastException！
```

最后一行必炸：无参 `toArray()` 返回的运行时类型是 `Object[]`。
这是泛型擦除最常被遇到的一个后果。

### 可变参数的"堆污染"

泛型可变参数本质上就是泛型数组，所以编译器会警告：

```java
static <T> List<T> listOf(T... items) {
    return new ArrayList<>(Arrays.asList(items));
}
```

```
警告: [unchecked] 参数化 vararg 类型T的堆可能已受污染
```

"堆污染"指的是：数组实际是 `Object[]`，有可能被塞进不该有的类型。
如果你的方法**只读这个数组、不把它暴露出去**，这个警告是安全的，
加 `@SafeVarargs` 声明一下即可：

```java
@SafeVarargs
static <T> List<T> safe(T... items) { return List.of(items); }
```

`@SafeVarargs` 只能加在 `static`、`final`、`private` 方法和构造器上
（因为可被重写的方法没法保证子类也安全）。
`List.of`、`Arrays.asList`、`EnumSet.of` 身上都有这个注解。

---

# 第四部分：用起来

## 13. 三个常用模式

这三个在实际项目里出现频率最高。

### 一、统一返回体 `Result<T>`

几乎每个 Web 项目都有一个：

```java
public record Result<T>(int code, String msg, T data) {

    public static <T> Result<T> ok(T data) {
        return new Result<>(0, "ok", data);
    }

    public static <T> Result<T> fail(String msg) {
        return new Result<>(-1, msg, null);
    }

    public <R> Result<R> map(Function<? super T, ? extends R> fn) {
        return data == null
                ? new Result<>(code, msg, null)
                : new Result<>(code, msg, fn.apply(data));
    }
}
```

```java
Result<Person> r = Result.ok(new Person("张三", 20));
Result<String> s = r.map(Person::name);
Result<Person> e = Result.fail("用户不存在");
```

实测输出：

```
Result[code=0, msg=ok, data=Person[name=张三, age=20]]
map -> Result[code=0, msg=ok, data=张三]
fail -> Result[code=-1, msg=用户不存在, data=null]
```

三个要点：

- 静态工厂写成**泛型方法** `static <T> Result<T> ok(T data)`，T 从参数推断，调用方不用写类型
- `fail` 的 `data` 是 `null`，T 推断不出来时写 `Result.<User>fail("...")`
- `map` 的函数参数用 `Function<? super T, ? extends R>`，这是 PECS 的标准应用

### 二、`Pair<A, B>`

```java
record Pair<A, B>(A first, B second) { }
```

能用具名的 `record` 就别用 `Pair`——`Pair<String, Integer>` 这种类型名毫无信息量，
看代码的人得回去翻定义才知道两个字段是什么。它适合的是**临时的、局部的**场合，
比如 Stream 中间步骤要同时带两个值。

### 三、泛型 Repo

```java
interface Repo<T, ID> {
    Optional<T> findById(ID id);
    List<T> findAll();
}

class MemoryRepo<T, ID> implements Repo<T, ID> {
    private final Map<ID, T> store = new LinkedHashMap<>();
    private final Function<T, ID> idFn;      // 怎么从实体取出 id，由构造时传入

    MemoryRepo(Function<T, ID> idFn) { this.idFn = idFn; }

    void save(T t) { store.put(idFn.apply(t), t); }

    public Optional<T> findById(ID id) { return Optional.ofNullable(store.get(id)); }

    public List<T> findAll() { return List.copyOf(store.values()); }
}
```

```java
MemoryRepo<Person, String> repo = new MemoryRepo<>(Person::name);
repo.save(new Person("张三", 20));
repo.findById("张三");       // Optional[Person[name=张三, age=20]]
repo.findById("王五");       // Optional.empty
```

注意 `idFn` 这个设计：泛型类里**拿不到 T 的具体结构**（不能调 `t.getId()`），
所以把"怎么取 id"作为函数传进来。这是泛型代码里很常见的手法——
类型参数只提供类型，具体行为靠函数参数注入。

> Spring Data JPA 是另一条路：靠反射和代理在运行时解析 `JpaRepository<User, Long>`
> 的类型实参（第 10 节说的"声明处的泛型信息能被反射读到"）。

---

## 14. 六个容易踩的坑

### 1. 用裸类型"图省事"

```java
List list = new ArrayList();      // 所有泛型检查都没了
Map map = new HashMap();
```

见到就改成带类型实参的版本。老项目里改不动的地方，至少别再新增。

### 2. 用 `@SuppressWarnings("unchecked")` 压警告

```java
@SuppressWarnings("unchecked")
List<User> users = (List<User>) someObject;      // 强转没有任何检查
```

这个强转**不做任何运行时检查**（擦除后没法检查），错了要等到某次 `get` 才崩。
如果非要用：

- 把注解加在**尽可能小的范围**上（单个局部变量，不是整个方法或类）
- 写一行注释说明"为什么这里是安全的"

### 3. 以为运行时能拿到类型实参

```java
class MyService<T> {
    void f() {
        // T 是什么？运行时不知道
    }
}
```

对象实例不知道自己的类型实参。两种绕法：

**构造时把 `Class<T>` 传进来**（类型令牌）：

```java
class MyService<T> {
    private final Class<T> type;
    MyService(Class<T> type) { this.type = type; }
}
new MyService<>(User.class);
```

**用匿名子类把实参写进 class 文件**（Jackson `TypeReference`、Spring `ParameterizedTypeReference` 的原理）：

```java
abstract class TypeRef<T> {
    final Type type;
    TypeRef() {
        this.type = ((ParameterizedType) getClass().getGenericSuperclass())
                .getActualTypeArguments()[0];
    }
}

TypeRef<List<String>> ref = new TypeRef<List<String>>() { };   // 注意末尾的 {}
```

实测 `ref.type` 输出：

```
java.util.List<java.lang.String>
```

末尾那个 `{}` 是关键——它创建了一个匿名子类，`TypeRef<List<String>>`
作为父类的泛型实参被写进了 class 文件，这是**声明处**信息，所以反射读得到。

### 4. 返回值用通配符

```java
List<? extends Order> load()       // 调用方很难用
```

通配符用在入参，返回值用具体类型。

### 5. 过度泛型化

```java
<T extends Comparable<? super T>, R extends Collection<? super T>> R f(List<? extends T> src, Supplier<R> fn)
```

能编译，但没人看得懂。泛型的目的是减少重复、提前发现错误；
一个签名要读三遍才明白时，它已经在制造问题了。
**只有一处使用的"通用类"，直接写具体类型。**

### 6. `List<Long>` 和 `List<Integer>` 混用

泛型挡不住这个：

```java
List<Integer> list = List.of(1, 2, 3);
list.contains(1L);                  // false，而且不报错
```

因为 `contains(Object)` 的参数不是泛型的。
数据库主键 `bigint` → `Long`，JSON 解析出来 → `Integer`，两边一比永远 `false`。
详见 [List 那篇](Java基础之List集合.md) 第 7 节。

---

## 15. 速查表

### 语法

| 写法 | 含义 |
|---|---|
| `class Box<T>` | 泛型类 |
| `interface Repo<T, ID>` | 泛型接口 |
| `static <T> T f(T t)` | 泛型方法（`<T>` 在返回值之前） |
| `<T extends Number>` | 有上界的类型参数 |
| `<T extends A & B>` | 多重边界（类在前，接口在后） |
| `List<?>` | 元素类型未知，只读 |
| `List<? extends T>` | 上界通配符，能读不能写 |
| `List<? super T>` | 下界通配符，能写读成 `Object` |
| `List`（裸类型） | 兼容老代码用的，新代码别写 |

### PECS

| 入参角色 | 用什么 | 例子 |
|---|---|---|
| 提供数据（生产者） | `? extends T` | `addAll(Collection<? extends E> c)` |
| 接收数据（消费者） | `? super T` | `copy(List<? super T> dest, ...)` |
| 既读又写 / 要绑定类型 | `T` | `copy(List<T> a, List<T> b)` |

### 九条限制

| 不能做 | 替代 |
|---|---|
| `List<int>` | `List<Integer>` |
| `new T()` | 传 `Supplier<T>` 或 `Class<T>` |
| `new T[n]` / `new List<String>[n]` | 传 `T[]` 或 `String[]::new` |
| `instanceof List<String>` | `instanceof List<?>` |
| 只靠泛型重载 | 改方法名 |
| `static T field` | 静态方法自己声明 `<T>` |
| `catch (T t)` | 捕获具体异常 |
| 泛型类继承 `Throwable` | 不要这么设计 |
| 实现 `Comparable<A>` + `Comparable<B>` | 只能选一个 |

### 常见 javac 报错对照

| 报错 | 原因 |
|---|---|
| `不兼容的类型: ArrayList<String>无法转换为List<Object>` | 泛型不变性（第 7 节） |
| `不兼容的类型: int无法转换为CAP#1` | 往 `? extends` 里写（第 8 节） |
| `不兼容的类型: CAP#1无法转换为Integer` | 从 `? super` 里读（第 8 节） |
| `创建泛型数组` | `new T[]` 或 `new List<String>[]` |
| `名称冲突: ... 具有相同疑符` | 只靠泛型重载 |
| `无法从静态上下文中引用非静态 类型变量 T` | 静态成员用了类的 T |
| `[unchecked] ... 未经过检查` | 用了裸类型或无检查强转 |

---

## 16. 最后十条

**一句话总结：泛型是写给编译器看的。编译期帮你挡住类型错误，运行时它就不在了——
所以才有那九条限制。**

1. **泛型的收益只有两条**：类型错误提前到编译期、取值不用强转。
2. **类型参数只在一个方法里用，就写成泛型方法**（`<T>` 放在返回值之前）；
   静态工具方法只能这么写。
3. **`List<String>` 不是 `List<Object>`。** 泛型不变，和数组的协变正好相反，
   所以不要混用数组和泛型。
4. **PECS**：集合给我提供数据用 `? extends`，接收我写入用 `? super`。
   通配符用在**入参**，返回值写具体类型。
5. **`? extends` 不能写（只能 `add(null)`），`? super` 读出来只是 `Object`。**
   报错里看到 `CAP#1` 就是这两件事。
6. **运行时拿不到类型实参。** 要用就传 `Class<T>`，或者用匿名子类
   （`new TypeRef<List<String>>() {}`）把实参写进 class 文件。
7. **`new T()`、`new T[n]`、`instanceof List<String>`、`static T` 都不行。**
   原因都是同一个：擦除。
8. **`(String[]) list.toArray()` 必崩**，要写 `list.toArray(String[]::new)`。
9. **裸类型 `List` 不要用。** 它能绕过所有检查，而 `ClassCastException`
   会报在一个你没写强转的地方。打开 `-Xlint:unchecked`。
10. **不要过度泛型化。** 只有一处使用的"通用类"，直接写具体类型；
    一个签名要读三遍才懂，它已经在制造问题了。

---

## 附：实测环境

| 项 | 值 |
|---|---|
| JDK | OpenJDK 21.0.11（LTS） |
| 系统 | macOS（darwin） |
| 编译参数 | `javac -Xlint:unchecked` |

文中的运行输出、`javac` 报错原文、`isBridge()` 的反射结果都来自本机实际执行。
报错信息是中文 locale 下的原样输出，英文环境下措辞不同但对应关系一致。

### 相关文档

- [Java 基础之 List 集合](Java基础之List集合.md) —— 第 6、7 节大量用到通配符和 `remove` 的重载
- [Java 基础之包装类](Java基础之包装类.md) —— `List<Integer>` 的装箱拆箱、`Integer` 缓存池
- [Java 基础反射获取构造函数](Java基础反射获取构造函数.md) —— `Class<T>` 作为类型令牌的用法
