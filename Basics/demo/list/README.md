# List 集合演示代码

《Java 基础之 List 集合》的全部可运行示例，共 **17 个文件**。
每个 `.java` 文件都是独立的、带 `main` 方法的完整程序，直接编译运行即可。

## 环境要求

- **JDK 21+**（用到了 `getFirst()` / `reversed()` 等 SequencedCollection 方法）
- JDK 16~20 只需删掉 `ListApiDemo` 里 JDK 21 那一小节即可运行
- 验证环境：OpenJDK 21.0.11，macOS，12 核

```bash
java -version    # 确认是 21 或更高
```

## 怎么运行

每个目录独立编译：

```bash
cd s03_traps
javac -encoding UTF-8 *.java
java IterationRemoveDemo
```

> `-encoding UTF-8` 必须加，否则中文注释在某些环境下会编译报错。

一次跑完某一节的所有程序：

```bash
cd s03_traps
javac -encoding UTF-8 *.java
for c in *.class; do java "${c%.class}"; echo; done
```

一次跑完全部：

```bash
for d in s0*/; do
  (cd "$d" && javac -encoding UTF-8 *.java && for c in *.class; do java "${c%.class}"; done)
done
```

清理：

```bash
find . -name "*.class" -delete
```

## 一个需要额外参数的程序

`ArrayListGrowthDemo` 的第 1 节用反射读 `ArrayList.elementData` 来观察真实容量。
JDK 17 之后 `java.util` 默认不对反射开放，所以要加参数：

```bash
cd s02_impl
javac -encoding UTF-8 ArrayListGrowthDemo.java
java --add-opens java.base/java.util=ALL-UNNAMED ArrayListGrowthDemo
```

不加也能跑，只是第 1 节会打印提示并跳过，第 2~4 节正常。

## 文件清单

| 目录 | 对应章节 | 文件 | 演示内容 |
|------|---------|------|---------|
| `s01_basics` | 1–3、18. 入门与泛型 | `ArrayVsListDemo` | 数组 vs List：扩容、删除、查找、基本类型 |
| | | `ListApiDemo` | 增删改查批量 + 五种遍历 + JDK 21 新方法 |
| | | `GenericListDemo` | 泛型不变性、`? extends`/`? super`、PECS、类型擦除 |
| `s02_impl` | 4–7. 实现类 | `ArrayListGrowthDemo` | **1.5 倍扩容实测** + 预设容量的收益 |
| | | `LinkedListDemo` | 打破「中间插入快」的误解 + 当队列/栈用 |
| | | `VectorStackDemo` | Vector/Stack 为什么弃用 + Stack 遍历顺序坑 |
| | | `PerformanceDemo` | 四种实现六个操作的性能横评 |
| `s03_traps` | 8–13. 坑 | `IterationRemoveDemo` | **CME 与「不报错但漏删」** + 五种正确写法 |
| | | `ArraysAsListDemo` | `Arrays.asList` 的四个坑 |
| | | `ImmutableListDemo` | 不可变 vs 不可修改视图，八种写法对比 |
| | | `SubListDemo` | subList 是视图：联动、失效、内存泄漏 |
| | | `RemoveOverloadDemo` | **`remove(1)` vs `remove(Integer.valueOf(1))`** |
| | | `ToArrayDemo` | `toArray` 的类型坑 + 数组互转 |
| `s04_sort` | 14–15. 排序查找 | `SortDemo` | Comparable/Comparator/多字段/稳定性/契约 |
| | | `SearchDemo` | equals 决定查找结果 + binarySearch + 建索引 |
| `s05_concurrent` | 16. 线程安全 | `ConcurrentListDemo` | 并发丢数据复现 + 三种解法的边界 |
| `s06_case` | 17. 综合 | `StudentManagerDemo` | 成绩管理：封装、分页、分组、防御性拷贝 |

## 注意事项

**1. 性能数字每次都不一样。** `PerformanceDemo`、`LinkedListDemo`、`SearchDemo`
里的毫秒数只用于说明**量级差异**，不要当成固定值。换机器、换 JDK 版本、
后台有别的进程在跑，数字都会变。

稳定的是方向：`LinkedList.get(i)` 一定远慢于 `ArrayList.get(i)`，
`HashSet.contains` 一定远快于 `List.contains`。

**2. `ConcurrentListDemo` 的输出带随机性。** 每次丢多少个元素、
有没有抛 `ArrayIndexOutOfBoundsException`、重复了几个，都不一定。
稳定的是「结果一定不对」这个结论。

**3. 两个程序跑得稍久：**

- `PerformanceDemo` —— 约 20 秒（跑了很多轮取最好成绩）
- `LinkedListDemo` —— 约 10 秒（第 2 节的 LinkedList 下标遍历本身就慢，这正是要演示的）

**4. `SubListDemo` 会分配约 20 MB 内存**用于演示内存泄漏。默认堆足够，无需额外参数。

## 最值得先跑的四个

时间有限的话，这四个「看到现象才会信」的价值最高：

1. **`IterationRemoveDemo`** —— 第 2 节：删 `[A, B, 删, 删]` 里的「删」，
   不抛异常，但只删掉一个。这种静默出错比抛异常危险得多。
2. **`RemoveOverloadDemo`** —— `List<Integer>` 上 `remove(1)` 删的是**下标 1**。
   一行代码，能编译、能运行、不报错，就是删错了元素。
3. **`SubListDemo`** —— 第 2、3 节：`subList` 改一下，原列表跟着变；
   原列表 `add` 一下，子列表直接抛 CME。
4. **`PerformanceDemo`** —— C 部分：同样查 10 万个元素里的最后一个，
   `ArrayList.contains` 1290 ms，`HashSet.contains` 266 μs，相差约 4800 倍。
