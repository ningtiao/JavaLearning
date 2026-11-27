# Java 基础之日期类

> 只列重点。输出均在 **JDK 21.0.11 / Asia/Shanghai** 实测。
> 一句话结论：**新项目只用 `java.time`，老 API 只在对接遗留代码时碰。**

---

## 1. 两套 API

| | 老 API（JDK 1.0 / 1.1） | 新 API（JDK 8+，JSR-310） |
|---|---|---|
| 类 | `Date`、`Calendar`、`SimpleDateFormat` | `LocalDate`、`LocalDateTime`、`Instant` 等 |
| 可变性 | **可变**，到处传递会被改 | **不可变**，线程安全 |
| 线程安全 | `SimpleDateFormat` **不安全** | 全部安全，`DateTimeFormatter` 可做静态常量 |
| 月份 | **0 开始**（0=一月） | 1 开始（1=一月） |
| 年份 | `Date` 构造里要减 1900 | 正常年份 |
| 时区 | 混在 `Date` 里，语义不清 | 类型上区分有/无时区 |
| 非法日期 | 默认**静默进位** | 直接抛异常 |

---

## 2. 新 API 核心类（按「要不要时区」挑）

| 类 | 含什么 | 典型用途 |
|---|---|---|
| `LocalDate` | 年月日 | 生日、入职日、账期 |
| `LocalTime` | 时分秒 | 营业时间、闹钟 |
| `LocalDateTime` | 年月日时分秒，**无时区** | 本地业务时间、不跨时区的记录 |
| `Instant` | 时间线上的一个瞬间（UTC 时间戳） | 日志时间、埋点、数据库存储 |
| `ZonedDateTime` | `LocalDateTime` + 时区 + 偏移 | 跨时区展示、会议时间 |
| `OffsetDateTime` | `LocalDateTime` + 固定偏移 | API 接口传输（比 Zoned 更稳） |
| `Duration` | **时间量**（秒/纳秒） | 耗时、超时、间隔 |
| `Period` | **日期量**（年/月/日） | 年龄、合同期限 |
| `DayOfWeek` / `Month` | 枚举 | 判断周末、月份逻辑 |
| `YearMonth` / `MonthDay` | 年月 / 月日 | 信用卡有效期、纪念日 |

**选型口诀**：
- 只关心「哪一天」→ `LocalDate`
- 存库、算先后、对外传 → `Instant` 或 `OffsetDateTime`
- 要给用户看本地时间 → `ZonedDateTime`
- **别用 `LocalDateTime` 存跨时区的数据**（它不带时区，比较和换算都会错）

---

## 3. 常用操作速查

### 创建

```java
LocalDate.now();                          // 当前日期
LocalDate.of(2024, 2, 10);                // 指定（月份就是 2，不是 1）
LocalDate.parse("2024-02-10");            // ISO 格式直接解析，无需 formatter
LocalDateTime.of(2024, 2, 10, 13, 5, 0);
Instant.now();
ZonedDateTime.now(ZoneId.of("Asia/Shanghai"));
```

### 取值 / 判断

```java
d.getYear(); d.getMonthValue(); d.getDayOfMonth();   // getMonth() 返回枚举，getMonthValue() 返回 int
d.getDayOfWeek();            // DayOfWeek.SATURDAY
d.isLeapYear();              // true
d.lengthOfMonth();           // 2024-02 -> 29
d.isBefore(other); d.isAfter(other); d.isEqual(other);
```

### 加减（返回新对象，**必须接住返回值**）

```java
d.plusDays(7);  d.minusMonths(1);  d.plusYears(1);
d.withDayOfMonth(1);         // 改成本月 1 号
d.with(TemporalAdjusters.lastDayOfMonth());        // 2024-02-10 -> 2024-02-29
d.with(TemporalAdjusters.next(DayOfWeek.MONDAY));  // 2024-02-10 -> 2024-02-12
d.with(TemporalAdjusters.firstDayOfNextMonth());
```

实测：`base.plusDays(10)` 后 `base` **没变**，还是 `2024-05-01`。

### 计算差值

```java
ChronoUnit.DAYS.between(a, b);      // 推荐，语义明确
ChronoUnit.YEARS.between(birth, today);   // 算年龄：1990-05-20 → 2026-11-27 = 36
Period.between(a, b);               // 得「几年几月几天」
Duration.between(t1, t2);           // 得秒/纳秒，用于耗时
```

### 格式化 / 解析

```java
// DateTimeFormatter 线程安全，做成静态常量复用
static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

String s = dateTime.format(FMT);
LocalDateTime t = LocalDateTime.parse("2024-02-10 13:05:00", FMT);
DateTimeFormatter.ISO_LOCAL_DATE;   // 内置常量，2024-02-10
```

### 时区转换

```java
Instant i = Instant.now();
ZonedDateTime z = i.atZone(ZoneId.of("Asia/Shanghai"));
Instant back = z.toInstant();
LocalDateTime ldt = z.toLocalDateTime();                  // 丢掉时区信息
Instant i2 = ldt.atZone(ZoneId.systemDefault()).toInstant();  // 补上时区才能转回去
```

---

## 4. 格式化模式字母（最容易写错的四对）

| 字母 | 含义 | 写错的后果 |
|---|---|---|
| `yyyy` | 年 | 正确 |
| **`YYYY`** | **周基准年** | 跨年周会错一年 |
| `MM` | 月 | 正确 |
| **`mm`** | **分钟** | `MM` 写成 `mm` 月份变分钟 |
| `HH` | 24 小时制 | 正确 |
| **`hh`** | **12 小时制** | 下午 13:05 显示成 01:05 |
| `dd` | 月中的天 | 正确 |
| `DD` | **一年中的第几天** | 2 月 10 日变成 41 |

实测（`2024-12-30`）：

```
yyyy-MM-dd  ->  2024-12-30     正确
YYYY-MM-dd  ->  2025-12-30     年份错了！
YYYY-ww     ->  2025-01        它把这天算成 2025 年第 1 周
HH:mm 对 13:05  ->  13:05
hh:mm 对 13:05  ->  01:05      丢了上下午
MM/mm 对 1月5分 ->  01/05      一模一样，看不出来
```

`YYYY` 的坑最阴：一年里只有年末那几天会错，测试期间几乎碰不到，到了 12 月底突然出事。**日常格式化一律用小写 `yyyy`。**

---

## 5. 必知的坑

### 5.1 `SimpleDateFormat` 不是线程安全的

- 内部用成员变量 `Calendar` 存中间状态，多线程共用会**解析出错误日期**或抛异常
- 做成 `static` 常量是最常见的生产事故写法
- 老代码里的三种救法：每次 new（浪费）、`ThreadLocal` 包一层、换成 `DateTimeFormatter`

### 5.2 老 API 月份从 0 开始

```java
Calendar.JANUARY == 0;  Calendar.DECEMBER == 11;
calendar.set(2024, 1, 1);     // 实测得到 2024-02-01，不是 1 月
```

`new Date(2024, 1, 1)` 更离谱：年份要传 `年-1900`，已废弃。

### 5.3 非法日期被静默修正

```java
new SimpleDateFormat("yyyy-MM-dd").parse("2023-02-30")
// 实测 -> Thu Mar 02 2023    悄悄进位，不报错
LocalDate.of(2023, 2, 29)
// -> DateTimeException: Invalid date 'February 29' as '2023' is not a leap year
```

老 API 必须 `setLenient(false)` 才会报错。新 API 默认严格。

### 5.4 月末加月份不可逆

```java
LocalDate.of(2024,1,31).plusMonths(1)              // 2024-02-29   被截断
LocalDate.of(2024,1,31).plusMonths(1).plusMonths(1) // 2024-03-29
LocalDate.of(2024,1,31).plusMonths(2)              // 2024-03-31   和上面不一样！
```

**加月份不满足结合律。** 算分期、订阅续费时要么一次性加够月数，要么明确定义「月末对齐」规则。

### 5.5 `Period` 和 `Duration` / `ChronoUnit` 不是一回事

```java
// 2024-01-31 到 2024-03-01
Period.between(...)                 // P1M1D  getDays() = 1
ChronoUnit.DAYS.between(...)        // 30     真实天数
Duration.ofHours(50).toDays()       // 2      整除截断，不是 2.08
```

`Period.getDays()` 只是「零头的天数」，**不是总天数**。要总天数用 `ChronoUnit.DAYS.between`。

### 5.6 `LocalDateTime` 不带时区

- 它表示「挂钟时间」，两个 `LocalDateTime` 比较大小，默认假设在同一时区
- 存库、跨服务传递、排序，都该用 `Instant` / `OffsetDateTime`
- 实测：`Instant` 的 UTC `2024-06-01T00:00` 在上海是 `2024-06-01T08:00+08:00`，差 8 小时

### 5.7 其他零散

- `Date` 的 `getYear()`/`getMonth()` 等方法全部废弃，别用
- `java.sql.Date` 继承 `java.util.Date` 但**丢掉时间部分**，`toInstant()` 直接抛异常
- `System.currentTimeMillis()` 会随系统时间调整跳变，**测耗时要用 `System.nanoTime()`**
- 时区用 `ZoneId.of("Asia/Shanghai")`，不要用已废弃的三字母缩写 `CST`（有四种含义）

---

## 6. 新旧 API 互转

```java
// 老 -> 新
Instant i = date.toInstant();
LocalDateTime ldt = date.toInstant().atZone(ZoneId.systemDefault()).toLocalDateTime();

// 新 -> 老
Date d = Date.from(instant);
Date d2 = Date.from(ldt.atZone(ZoneId.systemDefault()).toInstant());

// 时间戳
long ms = instant.toEpochMilli();
Instant i2 = Instant.ofEpochMilli(ms);
long sec = instant.getEpochSecond();
```

关键：**`LocalDateTime` 和 `Instant` 互转必须补时区**，这是转换代码最常出错的地方。

---

## 7. 实战片段

```java
// 今天的起止（查当日数据）
LocalDateTime start = LocalDate.now().atStartOfDay();            // 00:00:00
LocalDateTime end   = LocalDate.now().plusDays(1).atStartOfDay(); // 用左闭右开，别用 23:59:59

// 本月第一天 / 最后一天
LocalDate first = today.withDayOfMonth(1);
LocalDate last  = today.with(TemporalAdjusters.lastDayOfMonth());

// 算年龄
int age = (int) ChronoUnit.YEARS.between(birthday, LocalDate.now());

// 判断周末
boolean weekend = EnumSet.of(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY).contains(d.getDayOfWeek());

// 超时判断
if (Duration.between(createTime, Instant.now()).toMinutes() > 30) { /* 订单超时 */ }

// 遍历日期区间（JDK 9+）
start.datesUntil(end).forEach(System.out::println);
```

> 查区间数据用 **左闭右开** `[start, start+1天)`，不要用 `23:59:59` —— 会漏掉最后一秒内的毫秒级数据。

---

## 8. 检查清单

- [ ] 格式化用的是小写 `yyyy` 而不是 `YYYY`？
- [ ] 小时是 `HH`（24 小时制）还是误写成 `hh`？
- [ ] 月份是 `MM` 而不是 `mm`？
- [ ] 还有 `static SimpleDateFormat` 吗？换掉
- [ ] 加减日期的返回值接住了吗（不可变对象）？
- [ ] 算总天数用的是 `ChronoUnit.DAYS.between`，不是 `Period.getDays()`？
- [ ] 跨时区的数据用的是 `Instant`/`OffsetDateTime`，不是 `LocalDateTime`？
- [ ] `LocalDateTime` ↔ `Instant` 转换时指定时区了吗？
- [ ] 查区间是左闭右开，还是写了 `23:59:59`？
- [ ] 测耗时用的是 `nanoTime()` 还是 `currentTimeMillis()`？
