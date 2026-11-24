# Java 基础之 Math 与 Random

> 只讲重点：最常用的方法、最容易错的地方、实际项目里怎么用。
> 文中所有输出均在 **JDK 21.0.11 / macOS** 上实测，不是推测值。
> 可运行代码在 `demo/mathrandom/`，共 11 个文件。

---

## 目录

1. [Math 速查](#1-math-速查)
2. [四个取整方法（最容易记混）](#2-四个取整方法最容易记混)
3. [Math 的四个坑](#3-math-的四个坑)
4. [Random / Math.random() / ThreadLocalRandom / SecureRandom](#4-random--mathrandom--threadlocalrandom--securerandom)
5. [区间公式](#5-区间公式)
6. [Random 的六个坑](#6-random-的六个坑)
7. [JDK 17+ 的 RandomGenerator](#7-jdk-17-的-randomgenerator)
8. [实战场景](#8-实战场景)
9. [检查清单](#9-检查清单)
10. [demo 目录](#10-demo-目录)

---

## 1. Math 速查

`Math` 是 `java.lang` 下的工具类：`final` 类、构造方法 `private`、全部方法 `static`、不需要 import。只有两个常量 `Math.PI` 和 `Math.E`。

| 方法 | 说明 | 示例 |
|------|------|------|
| `abs(x)` | 绝对值 | `abs(-10)` = `10` |
| `max/min(a,b)` | 每次只比两个数 | `max(3,7)` = `7` |
| `pow(a,b)` | 幂，**返回 double** | `pow(2,10)` = `1024.0` |
| `sqrt(x)` / `cbrt(x)` | 平方根 / 立方根 | `sqrt(-1)` = `NaN`，`cbrt(-27)` = `-3.0` |
| `hypot(x,y)` | 斜边，不会中途溢出 | `hypot(3,4)` = `5.0` |
| `log(x)` / `log10(x)` | 自然对数 / 常用对数，**没有 log2** | `log10(1000)` = `3.0` |
| `toRadians/toDegrees` | 角度弧度互转，三角函数前必须调 | `sin(toRadians(30))` ≈ `0.5` |
| `floorDiv/floorMod` | 数学意义的整除和取模 | `floorMod(-7,3)` = `2` |
| `ceilDiv(a,b)` | 向上取整除法（**JDK 18+**） | `ceilDiv(10,3)` = `4` |
| `clamp(v,min,max)` | 限制到区间内（**JDK 21+**） | `clamp(150,0,100)` = `100` |
| `xxxExact(...)` | 溢出时抛 `ArithmeticException` | `addExact(MAX_VALUE,1)` → 异常 |

几个要记住的返回值：

```java
Math.sqrt(-1)        // NaN，不抛异常
Math.log(0)          // -Infinity
Math.pow(-8, 1.0/3)  // NaN（负数开奇次方要用 cbrt）
Math.max(1.0, NaN)   // NaN（有 NaN 结果就是 NaN）
```

**`Math` vs `StrictMath`**：`Math` 允许各平台用硬件指令加速，结果可能有 1~2 ulp 的平台差异；`StrictMath` 保证所有平台逐位一致。日常业务用 `Math`，跨机器要结果完全一致（分布式校验、确定性物理模拟、回放）用 `StrictMath`。

---

## 2. 四个取整方法（最容易记混）

**`round(x)` 的定义是 `floor(x + 0.5)`**，所有反直觉行为都能由它推出来。

| x | `ceil` | `floor` | `round` | `rint` | `(long)x` |
|---|--------|---------|---------|--------|-----------|
| 2.9 | 3.0 | 2.0 | 3 | 3.0 | 2 |
| 2.5 | 3.0 | 2.0 | **3** | **2.0** | 2 |
| 0.5 | 1.0 | 0.0 | 1 | 0.0 | 0 |
| -0.5 | **-0.0** | -1.0 | **0** | -0.0 | 0 |
| -2.1 | -2.0 | -3.0 | -2 | -2.0 | -2 |
| -2.5 | -2.0 | -3.0 | **-2** | -2.0 | -2 |
| -2.9 | -2.0 | -3.0 | -3 | -3.0 | -2 |

三个重点：

- **`round(-2.5)` 是 `-2` 不是 `-3`**：`floor(-2.5+0.5) = floor(-2.0) = -2`。`round` 对正负不对称，都朝 +∞ 方向。实测对 `-100.5 ~ 100.5` 之间所有 `x.5` 求和，数学期望是 0，`round` 后得到 **101**。
- **`rint` 是银行家舍入**，遇 `.5` 取偶数，所以大量数据求和不会系统性偏高。实测 `0.5, 1.5, ... 99.5` 共 100 个值：精确和 5000.0，`round` 得 5050.0（偏 50），`rint` 得 5000.0（偏 0）。这就是财务系统默认 `HALF_EVEN` 的原因。
- **`(int)` 强转是截断不是四舍五入**：朝 0 方向丢小数，正数等价 `floor`，负数等价 `ceil`。`(int) 3.9` = `3`，`(int) -3.9` = `-3`。而且溢出不报错：`(int) 1e10` = `2147483647`。

**`round` 的返回类型有两个版本**：

```java
Math.round(double)  // 返回 long
Math.round(float)   // 返回 int   <- 容易踩
```

```java
Math.round(3000000000.7)   // 3000000001      正确
Math.round(3000000000.7f)  // 2147483647      int 已溢出
Math.round(Double.NaN)     // 0               NaN 静默变成 0，最危险
Math.ceil(Double.NaN)      // NaN             ceil/floor 保持 NaN
```

**别自己手写 `floor(x + 0.5)`**：`x = 0.49999999999999994` 时，`x + 0.5` 的浮点结果恰好是 `1.0`，手算会得到 1。JDK 6 的 `Math.round` 就是这个 bug（JDK-6430675），现在的实现直接操作二进制位。

**选择指南**：

- 分页总页数 → `Math.ceilDiv(total, size)`
- 展示四舍五入的整数 → `Math.round`
- 大量数据求和求平均 → `Math.rint` 或 BigDecimal `HALF_EVEN`
- 钱 → BigDecimal，不要碰 double

---

## 3. Math 的四个坑

### 坑 1：`Math.abs` 可能返回负数

```java
Math.abs(Integer.MIN_VALUE)   // -2147483648    还是负的！
Math.abs(Long.MIN_VALUE)      // -9223372036854775808
```

`int` 范围 `-2147483648 ~ 2147483647` 不对称，`+2147483648` 表示不出来，取反溢出绕回自己。这是文档明确写的行为，不是 bug。**`abs` 的结果不能假设非负。** JDK 15+ 有会抛异常的 `Math.absExact`。

### 坑 2：整数溢出静默发生

```java
long wrong = 30 * 24 * 60 * 60 * 1000;   // -1702967296
long right = 30L * 24 * 60 * 60 * 1000;  // 2592000000
```

赋给 `long` 救不了，右边先按 `int` 算完才转换。必须让**第一个**操作数是 `long`，或用 `TimeUnit.DAYS.toMillis(30)`。

金额、库存、计数器、ID 这类「算错了比报错更糟」的地方，用 `Math.addExact` / `multiplyExact` / `toIntExact` 把静默溢出变成异常。

二分查找中点同理：`(low + high) / 2` 在接近 `MAX_VALUE` 时得到负数，要写 `low + (high - low) / 2` 或 `(low + high) >>> 1`。

### 坑 3：负数取模要用 `floorMod`

| a, b | `a / b` | `a % b` | `floorDiv` | `floorMod` |
|------|---------|---------|------------|------------|
| 7, 3 | 2 | 1 | 2 | 1 |
| -7, 3 | -2 | **-1** | -3 | **2** |
| 7, -3 | -2 | 1 | -3 | -2 |

`/` 和 `%` 的商向 0 截断，余数符号跟**被除数**；`floorXxx` 的商向 -∞ 取整，余数符号跟**除数**，所以除数为正时余数一定非负。Java 的 `%` 严格说是「取余」而不是「取模」。

**哈希分桶必须用 `floorMod`**，`Math.abs(hash) % n` 是错的：

```java
"polygenelubricants".hashCode()        // -2147483648，正好是 Integer.MIN_VALUE
Math.abs(hash) % 3                     // -2    负下标，数组访问直接越界
Math.floorMod(hash, 3)                 //  1    正确
Math.abs(Integer.MIN_VALUE) % 4        //  0    桶数是 2 的幂时反而看不出问题
```

这种 bug 的特征是线上跑半年没事，某天来了特定 key 就崩，极难复现。「我们线上跑着没事」不能当成写法正确的证据。

同样适用于：环形数组下标、时间/角度周期换算（`floorMod(3 - 5, 24)` = `22` 点，而 `(3-5) % 24` = `-2`）。

另一种写法 `hash & (n - 1)` **只有 n 是 2 的幂时**才等价于取模，HashMap 就是靠这个，所以它的容量总是 2 的幂。

### 坑 4：浮点精度，钱不要用 double

```java
0.1 + 0.2          // 0.30000000000000004
0.1 + 0.2 == 0.3   // false
19.99 * 5          // 99.94999999999999     应该是 99.95
19.99 * 3          // 59.97                 这次恰好对了 <- 最难办的地方
100.0 - 99.9       // 0.09999999999999432
```

原因：二进制表示不了 1/10（`0.0001100110011...` 无限循环），`double` 用 52 位存小数部分，到第 52 位被截断。`0.5 / 0.25 / 0.125` 这类分母是 2^n 的小数才精确。

```java
new BigDecimal(0.1)   // 0.1000000000000000055511151231257827021181583404541015625
```

「部分输入恰好算对」才是最危险的：测试容易全绿，上线后在某个订单金额上爆出来。

**保留 2 位小数的三种写法**，对 `1.005`（期望 `1.01`）：

| 写法 | 结果 | 说明 |
|------|------|------|
| `Math.round(x*100)/100.0` | **1.0** | 错。`1.005*100` = `100.49999999999999` |
| `String.format("%.2f", x)` | 1.01 | 对，但它是先转成最短十进制 `"1.005"` 再 HALF_UP |
| `new BigDecimal("1.005").setScale(2, HALF_UP)` | **1.01** | 正确，推荐 |

**BigDecimal 三条规则**：

1. 用字符串或 `valueOf` 构造，**绝不用 `new BigDecimal(double)`**
2. 比较用 `compareTo`，不用 `equals`（`"1.0".equals("1.00")` 是 `false`，因为 scale 不同）
3. `divide` 必须指定精度和舍入模式，否则除不尽抛 `ArithmeticException`

**金额两种方案**：

- `long` 存「分」：电商、支付、账务。精确、性能最好，要自己管单位换算
- `BigDecimal`：涉及汇率、利率、多位小数费率时更合适

```java
// 100 元平摊给 3 人，整数能保证总额不丢
long each = 10000 / 3;          // 3333
long remainder = 10000 % 3;     // 1，前 remainder 个人各多 1 分
// 结果 33.34 / 33.33 / 33.33，合计精确等于 100.00
```

**浮点比较**：

```java
a == b                                       // 不要用
Math.abs(a - b) < 1e-9                       // 绝对误差，常用
Math.abs(a-b) <= eps * Math.max(|a|, |b|)    // 相对误差，大数时更稳
```

绝对误差为什么不够：`Math.ulp(1e17)` = `16.0`，数越大一个 ulp 本身就超过阈值。

**NaN 和 Infinity 会沿计算链传播且不抛异常**，最危险的一环是 `Math.round(NaN)` = `0`。常见来源：`0.0/0.0`、`sqrt(负数)`、`log(负数)`、空集合求平均。入口处加 `Double.isFinite(x)` 校验，求平均用 `IntStream.average().orElse(0)`。

---

## 4. Random / Math.random() / ThreadLocalRandom / SecureRandom

四者的核心区别：

| | 可设种子 | 线程安全 | 并发性能 | 加密安全 |
|---|---|---|---|---|
| `Math.random()` | 否 | 是（共享实例） | 差 | 否 |
| `new Random()` | 是 | 是（CAS） | 差 | 否 |
| `ThreadLocalRandom.current()` | 否（`setSeed` 抛异常） | 是（每线程独立） | **好** | 否 |
| `new SecureRandom()` | 不该设 | 是 | 一般 | **是** |

**`Math.random()` 内部就是一个共享的 `Random`**：

```java
static final Random randomNumberGenerator = new Random();   // 全进程一个
public static double random() { return randomNumberGenerator.nextDouble(); }
```

所以它随机性没有任何优势，只是「不用 new、一行搞定」。全进程共享一个 `AtomicLong`，并发下有 CAS 竞争。

**实测 12 线程 × 300 万次 `nextInt(100)`**：

| 方式 | 耗时 |
|------|------|
| `Math.random()`（共享） | 8660 ms |
| 共享的 `Random` | 5083 ms |
| 共享的 `SecureRandom` | 11519 ms |
| `ThreadLocalRandom` | **65 ms** |
| `SplittableRandom.split()` | **64 ms** |
| 每线程一个 `L64X128Mix` | 79 ms |

差距来自 CAS 失败重试，线程越多越明显。**结论：业务代码里把 `Math.random()` 换成 `ThreadLocalRandom.current().nextInt(n)`**，既没竞争，又直接表达区间不会写错。

**Random 的原理**：48 位线性同余（LCG），`seed = (seed * 0x5DEECE66D + 0xB) & ((1<<48)-1)`，取状态高位作为输出。三个推论：

1. 周期只有 2^48 ≈ 2.8e14。每秒摇 1 亿个随机数，约 32 天用完。
2. **知道任意一次 `nextInt()` 的完整输出就能反推整个状态**，预测之后所有输出。
3. `nextLong()` 是拼两个 32 位结果，取值只有 2^48 种而不是 2^64 种，拿它当唯一 ID 不够。

第 2 点不是理论风险，`demo/mathrandom/s04_random_traps/SecureRandomDemo` 里有可运行的破解代码：截获两个 `nextInt()`，穷举 2^16 次定位状态，之后 5 次预测**全部命中**。

**什么时候必须用 SecureRandom**：会话 ID、密码重置链接、短信验证码、API Key、密钥 / IV / nonce / salt、CSRF token、抽奖红包，以及任何「猜中了有好处」的随机数。

性能不是理由：实测 `SecureRandom` 比 `Random` 慢约 18 倍，但每次调用约 **173 纳秒**，而一个 HTTP 请求要几毫秒。判断不了的时候就用 `SecureRandom`。

```java
// token 的正确姿势：生成随机字节 + Base64 URL 编码
byte[] buf = new byte[32];                   // 256 位
SECURE.nextBytes(buf);
String token = Base64.getUrlEncoder().withoutPadding().encodeToString(buf);

// 验证用常量时间比较，别用 String.equals（耗时会泄露猜对了几位）
MessageDigest.isEqual(expected.getBytes(), input.getBytes());
```

位数：128 位（16 字节）是业界下限，256 位用于长期凭证。低于 128 位必须配过期时间和失败次数限制。

---

## 5. 区间公式

**`nextInt(bound)` 是左闭右开 `[0, bound)`**，`bound` 本身永远取不到，`bound <= 0` 抛 `IllegalArgumentException`。

```java
r.nextInt(n)                        // [0, n)      正好覆盖长度为 n 的数组下标
r.nextInt(100) + 1                  // [1, 100]
r.nextInt(1, 101)                   // [1, 101)    JDK 17+ Random 也有了，意图最清楚
min + r.nextInt(max - min + 1)      // [min, max]  通用公式
```

用 `Math.random()` 的话：

```java
(int)(Math.random() * (max - min + 1)) + min    // [min, max] 闭区间
```

推导：`Math.random()` ∈ `[0,1)` → 乘 n 得 `[0,n)` → 强转截断得 `{0..n-1}` 共 n 个值 → 平移到 min → 闭区间有 `max-min+1` 个值所以 `n = max-min+1`。

**四个常见写错**（实测验证）：

```java
(int) Math.round(Math.random() * 5)   // 想要 [0,5]，但 0 和 5 的概率只有中间值一半
                                      // 60 万次分布：[59755, 120082, 119874, 120363, 119997, 59929]
(int)(Math.random() * 9) + 1          // 想要 [1,10]，实际是 [1,9]，10 永远抽不中
(int) Math.random() * 100             // 永远是 0！强转优先级高于乘法
Math.random() < 1 / 3                 // 1/3 是整数除法 = 0，条件永不成立
```

第 2 个在抽奖代码里会导致「一等奖从来没人中」，而且不报错。

---

## 6. Random 的六个坑

### 坑 1：在循环里 new Random

```java
for (int i = 0; i < 10; i++) new Random(42).nextInt(100);
// [30, 30, 30, 30, 30, 30, 30, 30, 30, 30]  十个一样

for (int i = 0; i < 10; i++) new Random(System.currentTimeMillis()).nextInt(100);
// [73, 73, 73, 73, 73, 73, 73, 73, 73, 73]  循环跑完还在同一毫秒
```

不带种子的 `new Random()` 在 JDK 8+ 用 `seedUniquifier` 参与种子计算，结果不会重复，但仍然浪费：实测 100 万次，每次 new 要 **95 ms**，复用一个实例 **13 ms**。

Random 实例应该长期持有（静态常量），或直接用 `ThreadLocalRandom.current()`。

### 坑 2：多实例撞种子

三台机器同一秒调用 `new Random(当前秒)`，生成的序列**完全一致**。单机测试全绿，上线部署多台后开始出现重复订单号。

顺便量化一下「随机 ≠ 唯一」：4 位随机数（1 万种）只要 **118** 个订单就有 50% 概率撞上。唯一 ID 的正解是 UUID 或雪花算法，不是随机数。

### 坑 3：自己用 `%` 缩小范围

```java
Math.abs(r.nextInt()) % n    // 有偏差，而且可能返回负数
r.nextInt(n)                 // JDK 内部做了拒绝采样，无偏
```

偏差来源：2^31 个值分到 n 个桶，n 不能整除时余数小的桶会多分一个。取 `n = 3 × 2^29` 实测：取模法前一半区间 **62.48%** / 后一半 **37.52%**（理论值 62.5/37.5），而 `nextInt(n)` 是 49.96% / 50.04%。

`nextInt(bound)` 的拒绝采样就是那个 `do-while`，把造成偏差的尾部区间丢掉重摇。小 n 的偏差可以忽略，但你不会每次都去核算 n 和 2^31 的整除关系。

### 坑 4：多线程

两个层面：

1. `Random` 本身线程安全（`AtomicLong` + CAS），共享不会算错，但有竞争，吞吐下降（见上面的 5083ms vs 65ms）。
2. **`ThreadLocalRandom.current()` 的返回值不能跨线程传递**。它返回的是当前线程的实例，传出去后多个线程共用同一个无锁实例，状态更新互相覆盖，随机性被破坏。要在每个用到的地方现场调 `current()`。

### 坑 5：边界差一，不报错

```java
prizes[r.nextInt(prizes.length)]       // 正确
prizes[r.nextInt(prizes.length - 1)]   // 最后一个奖项永远抽不到
prizes[r.nextInt(prizes.length + 1)]   // 10 万次里越界 19960 次，约 1/5
```

第 3 个在线上表现为「80% 请求正常，20% 报 500」，日志看着像随机故障。

### 坑 6：把「随机」当成「不重复」

从 `[1,100]` 随机取 20 次，实测只有 19 个不同的值。生日问题：365 天里 23 个人就有 51% 概率同生日；100 万个值里取 1178 次就有 50% 概率重复。

要不重复必须换算法，不能靠多摇几次：

| 方案 | 适用 | 实测代价 |
|------|------|---------|
| 全集洗牌取前 n 个 | 全集不大（抽奖、发牌、随机排序） | O(n) |
| Set 去重 + 循环补齐 | n << 全集 | 100 里取 20 摇 21 次；取 95 摇 **270** 次 |
| UUID / 雪花 / 数据库序列 | 要全局唯一 | — |

### 写出可测试的随机代码

把随机源作为依赖传进来：

```java
// 生产
new Lottery(ThreadLocalRandom.current()::nextInt)
// 测试
new Lottery(bound -> 0)            // 永远第一个
new Lottery(bound -> bound - 1)    // 永远最后一个
```

---

## 7. JDK 17+ 的 RandomGenerator

JEP 356 把随机数生成器抽象成了 `RandomGenerator` 接口，`Random` / `SecureRandom` / `ThreadLocalRandom` / `SplittableRandom` **全都是它的实现**，所以迁移零成本：把参数类型从 `Random` 改成 `RandomGenerator`，老调用方依然编译通过。

实测本机可用算法（部分）：

| 算法 | 状态位数 | 周期 | 可分裂 | 可跳跃 |
|------|---------|------|--------|--------|
| `Random` | 48 | 约 2^48 | | |
| `SplittableRandom` | 64 | 约 2^64 | 是 | |
| `L32X64MixRandom`（默认） | 96 | 约 2^95 | 是 | |
| `L64X128MixRandom` | 192 | 约 2^191 | 是 | |
| `Xoshiro256PlusPlus` | 256 | 约 2^255 | | 是 |
| `L128X1024MixRandom` | 1152 | 约 2^1151 | 是 | |

```java
RandomGenerator.of("L64X128MixRandom")                        // 按名字
RandomGeneratorFactory.of("L64X128MixRandom").create(42)      // 带种子，可复现
RandomGenerator.getDefault()                                  // L32X64MixRandom（不保证跨版本稳定）
```

**`SplittableRandom`：并行任务里分裂出独立随机源**。从同一个种子 `split()` 出的子生成器，两次运行结果完全一致——**并行计算也能复现**，这是它的核心价值。注意它本身**不是线程安全的**，一个实例只给一个线程用，最好在主线程 split 好再分发。

**怎么选**：

- Web 后端业务随机（分流、退避、打散）→ `ThreadLocalRandom.current()`
- 要可复现（单测、压测数据、游戏种子）→ `RandomGeneratorFactory.of("L64X128MixRandom").create(seed)`，算法名写死就不会随 JDK 版本漂移
- 并行计算 → `SplittableRandom`
- 安全相关 → `SecureRandom`，没有替代品

---

## 8. 实战场景

### 8.1 短信验证码

```java
private static final SecureRandom SECURE = new SecureRandom();   // 静态复用

String code = String.format("%06d", SECURE.nextInt(1_000_000));
```

`%06d` 补零不能省，否则 `nextInt` 产生 42 就变成 2 位验证码。写 `100000 + nextInt(900000)` 也对，但排除了所有前导零组合，空间从 100 万降到 90 万。

**6 位数字只有 100 万种，安全必须靠组合措施**：SecureRandom + 5 分钟过期 + 错 3~5 次锁定 + 60 秒内只发一次 + 一次性（验证后立即删除）+ 常量时间比较。缺一不可。

### 8.2 图形验证码字符集

剔除易混淆字符，否则用户输错率飙升：

```java
// 去掉数字 0 1 2 5 8、大写 B I O S Z、小写 b g i l o q s z
String SAFE = "34679ACDEFGHJKLMNPQRTUVWXYacdefhjkmnprtuvwxy";   // 44 个
```

4 位的可选空间从 `62^4 = 1477 万` 降到 `44^4 = 375 万`，但图形验证码靠「人能认机器难认 + 一次性 + 限流」，不靠穷举难度，**可用性优先是对的**。

只有验证码**内容**要 SecureRandom，旋转角度、偏移、干扰线这些展示效果用 `ThreadLocalRandom` 就行。

### 8.3 随机密码：必须保证每类字符至少一个

从混合字符集随机取 12 个，实测 10 万次只有 **62.90%** 满足「四类字符都有」，约 37% 会被密码强度校验打回。

正确做法是「每类先占一个 + 剩下随机填 + 整体洗牌」：

```java
char[] pwd = new char[length];
pwd[0] = LOWER.charAt(SECURE.nextInt(LOWER.length()));
pwd[1] = UPPER.charAt(SECURE.nextInt(UPPER.length()));
pwd[2] = DIGIT.charAt(SECURE.nextInt(DIGIT.length()));
pwd[3] = SPECIAL.charAt(SECURE.nextInt(SPECIAL.length()));
String all = LOWER + UPPER + DIGIT + SPECIAL;
for (int i = 4; i < length; i++) pwd[i] = all.charAt(SECURE.nextInt(all.length()));

// 最后这步 Fisher-Yates 洗牌不能省，否则「第1位小写、第2位大写」的结构固定，搜索空间缩小
for (int i = length - 1; i > 0; i--) {
    int j = SECURE.nextInt(i + 1);
    char t = pwd[i]; pwd[i] = pwd[j]; pwd[j] = t;
}
```

实测 10 万次，这个写法 **100% 合规**。

### 8.4 按权重抽奖

```java
// 权重用万分比配置：iPhone 1, 耳机 20, 100元券 200, 10元券 1779, 谢谢参与 8000
int r = random.nextInt(totalWeight);        // [0, total)
for (Prize p : prizes) {
    r -= p.weight();
    if (r < 0) return p;                    // 注意是 < 0 而不是 <= 0
}
```

`nextInt(total)` 配 `r < 0` 刚好覆盖所有段，权重为 0 的奖项天然不会中（实测 10 万次一次没中）。写成 `nextInt(total) + 1` 或 `r <= 0`，最后一个奖项的概率就错了。

**两个常见错误实现**：

1. `if` 串联概率但漏写 `else` → 一次抽奖同时命中多个奖项
2. 每个奖项独立摇一次 → 实测「谢谢参与」从 80% 掉到约 78%，前面的奖项全被放大，意味着多送出去的奖品和钱

**三种实现怎么选**：

| 实现 | 复杂度 | 适用 |
|------|--------|------|
| 累减线性扫描 | O(n) | 奖品 < 100 个，代码最短，别过度设计 |
| 前缀和 + 二分 | O(log n) | 奖品上千、权重稳定 |
| Alias Method | O(1) | 超高频 + 权重固定（权重一变要重建表） |

二分法有个坑：`Arrays.binarySearch` 找不到精确值时返回 `-(插入点)-1`，必须做 `if (idx < 0) idx = -idx - 1;` 转换，漏了就是负数下标越界。

**上线前必做概率校验**（抽奖是最容易「错了也没人发现」的功能）。实测 200 万次：

| 奖品 | 目标% | 实际% | 命中数 |
|------|-------|-------|--------|
| iPhone | 0.0100 | 0.0098 | 196 |
| 蓝牙耳机 | 0.2000 | 0.2100 | 4200 |
| 100 元券 | 2.0000 | 1.9815 | 39630 |
| 10 元券 | 17.7900 | 17.8369 | 356738 |
| 谢谢参与 | 80.0000 | 79.9618 | 1599236 |

误差阈值要按**二项分布的标准差** `σ = sqrt(p(1-p)/n)` 算，取 4σ 覆盖 99.99% 的正常波动。固定写「误差小于 0.1%」的断言，会让低概率奖项永远通过、高概率奖项偶尔失败。

要验证 0.01% 的 iPhone，期望命中数 `n × 0.0001` 要达到 100 次以上，所以 n ≥ 100 万。这也解释了为什么「我抽了 1000 次没中大奖」说明不了概率有问题。

**库存控制**：不能「先按概率抽，中了再查库存，没库存就返回谢谢参与」——那样活动后期实际中奖率远低于宣传值。要在**抽奖前**剔除库存为 0 的奖品，按剩余权重归一化。实测 2000 次抽奖，iPhone/耳机/券全部无超发。

**保底机制**：2% 中奖率下，连抽 100 次不中的概率是 13.26%，10 万用户里约 1.3 万人会遇到，一定会投诉。三种做法：硬保底（第 N 次必中）、递增概率（前 40 次 2%，之后每次 +6%）、预分配中奖序号（送出数量精确可控，财务好核算）。

### 8.5 拼手气红包：随机金额但总额必须精确

```java
// 二倍均值法（微信红包的经典做法）
long remain = total;
for (int i = 0; i < n - 1; i++) {
    long max = Math.max(1, remain / (n - i) * 2 - 1);
    max = Math.min(max, remain - (n - i - 1));      // 保证后面每人至少 1 分
    long amount = 1 + SECURE.nextLong(max);
    result[i] = amount;
    remain -= amount;
}
result[n - 1] = remain;        // 最后一个人兜底，总额必然精确
```

抽取区间是 `[1, 剩余/剩余人数 × 2]`，期望值恒等于「剩余平均」，不会出现前面的人系统性拿得多。

对比「随机选 n-1 个切点」的切割法（200 元分 10 人，各模拟 1 万次）：二倍均值法最大值 11199 分，切割法 15511 分。产品上通常选二倍均值法，体验更平滑，不会出现「99% 被一个人拿走」。

三个要点：全程 `long` 存**分**、最后一人直接拿剩余金额、红包有金钱价值用 SecureRandom。

### 8.6 其他常见用法

```java
// 分页总页数
int pages = Math.ceilDiv(total, pageSize);              // JDK 18+

// 哈希分片 / 灰度分桶
int shard = Math.floorMod(key.hashCode(), shardCount);

// 进度百分比限制在 0~100
int percent = Math.clamp(done * 100 / total, 0, 100);   // JDK 21+

// 重试指数退避 + 抖动（避免惊群）
long base = Math.min(maxDelay, baseDelay * (1L << attempt));
long delay = base / 2 + ThreadLocalRandom.current().nextLong(base / 2 + 1);

// 缓存过期时间打散，避免同时失效引起的缓存雪崩
int ttl = baseTtl + ThreadLocalRandom.current().nextInt(300);

// 随机负载均衡选节点
Node node = nodes.get(ThreadLocalRandom.current().nextInt(nodes.size()));

// 洗牌（传入 Random 可复现，测试友好；别对 List.of() 洗牌，会抛 UnsupportedOperationException）
Collections.shuffle(list, new Random(42));

// 仿真数据用正态分布更真实：μ + σ * nextGaussian()
double latency = 50 + 15 * random.nextGaussian();
```

---

## 9. 检查清单

**Math**

- [ ] 用了 `Math.abs` 的地方，有没有假设结果非负？
- [ ] 取模分桶是 `floorMod` 还是 `abs % n`？
- [ ] 时间/金额的乘法，第一个操作数是 `long` 吗？
- [ ] 计数器、库存、ID 的加减，用了 `addExact` 吗？
- [ ] 自己写的二分查找，中点是 `low + (high-low)/2` 吗？
- [ ] 钱的计算链里有 `double` 吗？`BigDecimal` 是字符串构造的吗？
- [ ] `round` 接的是 `long` 还是 `int`？传的是 `double` 还是 `float`？
- [ ] 可能出现 `NaN` 的地方（除零、空集合求平均）有校验吗？

**Random**

- [ ] Random 实例是复用的，还是在循环/方法里 new 的？
- [ ] 缩小范围用的是 `nextInt(bound)`，还是自己 `%`？
- [ ] 并发代码用的是 `ThreadLocalRandom.current()` 吗？实例有没有被传给别的线程？
- [ ] `nextInt(n)` 的 n 和数组长度对得上吗（不加不减）？
- [ ] 这个随机数「被猜中」会有损失吗？如果会，用的是 `SecureRandom` 吗？
- [ ] 需要「不重复」的地方，用的是洗牌/UUID，还是指望随机不撞？
- [ ] 随机逻辑能在测试里复现吗（随机源是可注入的吗）？

---

## 10. demo 目录

全部 11 个文件在 `demo/mathrandom/`，每个都是独立的 `main` 程序。

```bash
cd demo/mathrandom/s01_math_basics
javac -encoding UTF-8 *.java && java MathBasicDemo
```

> `-encoding UTF-8` 必须加，否则中文注释在某些环境下编译报错。

| 目录 | 文件 | 内容 |
|------|------|------|
| `s01_math_basics` | `MathBasicDemo` | 常量、abs/max/pow/sqrt/hypot、三角对数、`ceilDiv`/`clamp`/`fma`、StrictMath |
| | `RoundingDemo` | **四个取整方法对照表**、round 不对称、rint 银行家舍入、保留小数的三种写法 |
| `s02_math_traps` | `OverflowDemo` | `abs(MIN_VALUE)`、静默溢出、`xxxExact`、`floorMod`、**hash 分桶实战**、二分中点 |
| | `PrecisionDemo` | 浮点误差来源、Kahan 求和、浮点比较、BigDecimal / long 存分、NaN 传播 |
| `s03_random_basics` | `RandomBasicDemo` | 构造与种子、nextInt 家族、nextGaussian 分布直方图、流式 API、**LCG 原理手动复现** |
| | `MathRandomDemo` | 区间映射公式推导、**四个常见写错**、内部实现、三者性能对比 |
| `s04_random_traps` | `RandomTrapsDemo` | 六个坑全部可复现：循环 new、撞种子、取模偏差、并发、边界差一、随机≠不重复 |
| | `SecureRandomDemo` | **可运行的 Random 破解代码**、算法与熵源、性能、token 生成、必用清单 |
| `s05_modern` | `RandomGeneratorDemo` | JDK 17 接口体系、算法清单、ThreadLocalRandom、SplittableRandom、**并发性能横评** |
| `s06_case` | `VerifyCodeDemo` | 验证码服务（过期+限次+一次性）、字符集设计、强密码、邀请码校验位、token、红包 |
| | `LotteryDemo` | 两种错误实现、三种正确实现、**概率校验**、库存控制、三种保底机制 |

最值得先跑的四个：

1. **`RoundingDemo`** 第 2 节 —— `round(-2.5)` 为什么是 `-2`
2. **`OverflowDemo`** 第 5 节 —— `Math.abs(hash) % n` 给出负下标的完整复现
3. **`SecureRandomDemo`** 第 1 节 —— 截获两个 `nextInt()` 后预测 5 次全部命中
4. **`RandomGeneratorDemo`** 第 6 节 —— 共享 Random 8660ms vs ThreadLocalRandom 65ms

跑完清理：`find . -name "*.class" -delete`
