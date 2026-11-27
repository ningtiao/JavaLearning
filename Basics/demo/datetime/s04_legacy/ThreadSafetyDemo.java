import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.time.*;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 实战四：SimpleDateFormat 的并发事故复现，以及老代码怎么迁移。
 * <p>
 * 这是 Java 日期相关最经典的生产事故，而且静态 formatter 是很多团队的"规范"写法。
 */
public class ThreadSafetyDemo {

    /** 典型的错误写法：静态共享 SimpleDateFormat */
    private static final SimpleDateFormat UNSAFE = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");

    /** 正确写法之一：DateTimeFormatter 本身线程安全 */
    private static final DateTimeFormatter SAFE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

    /** 正确写法之二：老代码最小改动，用 ThreadLocal 包一层 */
    private static final ThreadLocal<SimpleDateFormat> TL =
            ThreadLocal.withInitial(() -> new SimpleDateFormat("yyyy-MM-dd HH:mm:ss"));

    public static void main(String[] args) throws Exception {
        reproduceFormatCorruption();
        reproduceParseException();
        theSafeWays();
        migrationTable();
        legacyInterop();
    }

    // ------------------------------------------ 复现：格式化出错
    private static void reproduceFormatCorruption() throws Exception {
        System.out.println("=== 1. 复现：多线程 format 得到错误结果 ===");
        System.out.println("10 个线程共用一个 static SimpleDateFormat，");
        System.out.println("每个线程格式化【自己专属的】日期，然后检查结果对不对。");
        System.out.println("（必须用不同的日期才能看出问题：如果所有线程格式化同一个时间，");
        System.out.println("  共享的 calendar 被反复设成相同值，错误就被掩盖了）\n");

        int threads = 10, perThread = 20_000;
        Set<String> wrongResults = ConcurrentHashMap.newKeySet();
        AtomicInteger errors = new AtomicInteger();

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch go = new CountDownLatch(1);
            for (int t = 0; t < threads; t++) {
                final int idx = t;
                // 第 t 个线程只格式化 2024-01-01 + t 天，期望结果固定
                Date mine = Date.from(LocalDate.of(2024, 1, 1).plusDays(idx)
                        .atTime(10, 0, 0).atZone(ZoneId.systemDefault()).toInstant());
                String expected = String.format("2024-01-%02d 10:00:00", idx + 1);
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        go.await();
                        for (int i = 0; i < perThread; i++) {
                            String s = UNSAFE.format(mine);   // 无同步，故意的
                            if (!expected.equals(s)) {
                                errors.incrementAndGet();
                                if (wrongResults.size() < 10) {
                                    wrongResults.add("期望 " + expected + "  实际得到 " + s);
                                }
                            }
                        }
                    } catch (Throwable e) {
                        errors.incrementAndGet();
                        if (wrongResults.size() < 10) {
                            wrongResults.add("抛异常: " + e.getClass().getSimpleName());
                        }
                    }
                });
            }
            ready.await();
            go.countDown();
        }

        System.out.println("  总调用 " + (threads * perThread) + " 次，错误 " + errors.get() + " 次");
        if (wrongResults.isEmpty()) {
            System.out.println("  本次没复现（并发问题有随机性，多跑几次）");
        } else {
            System.out.println("  错误结果样例：");
            wrongResults.forEach(s -> System.out.println("    " + s));
        }
        System.out.println();
        System.out.println("  根因：SimpleDateFormat 继承的 DateFormat 有一个成员字段");
        System.out.println("        protected Calendar calendar;");
        System.out.println("        format() 内部先 calendar.setTime(date)，再逐个字段取值。");
        System.out.println("        A 线程刚 setTime，B 线程把 calendar 改成了别的时间，");
        System.out.println("        A 接着读到的就是 B 的数据 —— 得到一个从未存在过的时间字符串。");
    }

    // ------------------------------------------ 复现：parse 抛异常
    private static void reproduceParseException() throws Exception {
        System.out.println("\n=== 2. 复现：多线程 parse 抛异常或解析出错 ===");
        System.out.println("parse 比 format 更危险，它会抛 NumberFormatException —— ");
        System.out.println("这个异常名字和日期毫无关系，排查时根本想不到是 formatter 的问题。\n");

        String input = "2024-06-01 12:30:15";
        int threads = 10, perThread = 20_000;
        Map<String, Integer> problems = new ConcurrentHashMap<>();
        AtomicInteger wrongValue = new AtomicInteger();
        Date expected;
        synchronized (UNSAFE) {
            expected = UNSAFE.parse(input);
        }

        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            CountDownLatch ready = new CountDownLatch(threads);
            CountDownLatch go = new CountDownLatch(1);
            for (int t = 0; t < threads; t++) {
                pool.submit(() -> {
                    ready.countDown();
                    try {
                        go.await();
                    } catch (InterruptedException ignored) {
                    }
                    for (int i = 0; i < perThread; i++) {
                        try {
                            Date d = UNSAFE.parse(input);
                            if (!expected.equals(d)) {
                                wrongValue.incrementAndGet();
                            }
                        } catch (Throwable e) {
                            problems.merge(e.getClass().getSimpleName(), 1, Integer::sum);
                        }
                    }
                });
            }
            ready.await();
            go.countDown();
        }

        System.out.println("  总调用 " + (threads * perThread) + " 次");
        System.out.println("  解析出【错误日期】 " + wrongValue.get() + " 次（不报错，静默错误，最可怕）");
        System.out.println("  抛异常统计 : " + (problems.isEmpty() ? "本次没复现，多跑几次" : problems));
        System.out.println();
        System.out.println("  线上表现：接口偶发 500，日志里是 NumberFormatException: multiple points");
        System.out.println("  或者 For input string: \"\"，重试一次就好了，看着像「网络抖动」。");
        System.out.println("  真正致命的是静默错误 —— 日期被解析成别的值，数据已经写进库了。");
    }

    // ------------------------------------------ 三种正确写法
    private static void theSafeWays() throws Exception {
        System.out.println("\n=== 3. 三种正确写法 + 性能对比 ===");

        LocalDateTime now = LocalDateTime.of(2024, 6, 1, 12, 30, 15);
        Date date = new Date(1717216215123L);
        int threads = 10, perThread = 100_000;

        System.out.println("  方案 A  DateTimeFormatter 静态常量（推荐）");
        System.out.println("          " + now.format(SAFE));
        long a = bench(threads, perThread, () -> SAFE.format(now));

        System.out.println("  方案 B  ThreadLocal<SimpleDateFormat>（老代码最小改动）");
        System.out.println("          " + TL.get().format(date));
        long b = bench(threads, perThread, () -> TL.get().format(date));

        System.out.println("  方案 C  每次 new SimpleDateFormat（能用但浪费）");
        long c = bench(threads, perThread,
                () -> new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(date));

        System.out.println("  方案 D  synchronized 共享实例（能用但有锁竞争）");
        long d = bench(threads, perThread, () -> {
            synchronized (UNSAFE) {
                return UNSAFE.format(date);
            }
        });

        System.out.println("\n  " + threads + " 线程 × " + perThread + " 次格式化：");
        System.out.printf("    A DateTimeFormatter      %6d ms%n", a);
        System.out.printf("    B ThreadLocal            %6d ms%n", b);
        System.out.printf("    C 每次 new               %6d ms%n", c);
        System.out.printf("    D synchronized           %6d ms%n", d);
        System.out.println("  （数字每次跑会变，看相对关系）");
        System.out.println();
        System.out.println("  选择建议：");
        System.out.println("    新代码一律 DateTimeFormatter，没有任何理由用 SimpleDateFormat");
        System.out.println("    老代码改不动签名时用 ThreadLocal，但记得在线程池场景下它不会自动回收");
        System.out.println("    synchronized 在高并发下是瓶颈，而且解决的是「不该存在的共享」");
    }

    private static long bench(int threads, int perThread, Callable<String> task) throws Exception {
        try (ExecutorService pool = Executors.newFixedThreadPool(threads)) {
            runAll(pool, threads, 5_000, task);          // 预热
            long start = System.nanoTime();
            runAll(pool, threads, perThread, task);
            return (System.nanoTime() - start) / 1_000_000;
        }
    }

    private static void runAll(ExecutorService pool, int threads, int times, Callable<String> task)
            throws Exception {
        CountDownLatch latch = new CountDownLatch(threads);
        for (int t = 0; t < threads; t++) {
            pool.submit(() -> {
                try {
                    for (int i = 0; i < times; i++) {
                        task.call();
                    }
                } catch (Exception ignored) {
                } finally {
                    latch.countDown();
                }
            });
        }
        latch.await();
    }

    // ------------------------------------------ 迁移对照表
    private static void migrationTable() {
        System.out.println("\n=== 4. 老 API -> 新 API 迁移对照 ===");
        System.out.println("  老写法                                    新写法");
        System.out.println("  " + "-".repeat(76));
        row("new Date()", "Instant.now() / LocalDateTime.now()");
        row("new Date(millis)", "Instant.ofEpochMilli(millis)");
        row("date.getTime()", "instant.toEpochMilli()");
        row("sdf.format(date)", "formatter.format(temporal)");
        row("sdf.parse(str)", "LocalDateTime.parse(str, formatter)");
        row("cal.add(Calendar.DAY_OF_MONTH, 7)", "date.plusDays(7)");
        row("cal.set(Calendar.DAY_OF_MONTH, 1)", "date.withDayOfMonth(1)");
        row("cal.get(Calendar.MONTH) + 1", "date.getMonthValue()");
        row("cal.getActualMaximum(DAY_OF_MONTH)", "date.lengthOfMonth()");
        row("d1.before(d2) / d1.after(d2)", "t1.isBefore(t2) / t1.isAfter(t2)");
        row("(d2.getTime()-d1.getTime())/86400000", "ChronoUnit.DAYS.between(d1, d2)");
        row("new GregorianCalendar().isLeapYear(y)", "Year.isLeap(y) / date.isLeapYear()");

        System.out.println("\n  那个「除以 86400000」算天数的写法，错在两个地方：");
        LocalDate d1 = LocalDate.of(2024, 3, 1);
        LocalDate d2 = LocalDate.of(2024, 3, 10);
        System.out.println("    1 整除截断：相差 9 天 23 小时会算成 9 天");
        System.out.println("    2 跨夏令时的那一天只有 23 小时，结果会少一天");
        System.out.println("    ChronoUnit.DAYS.between(" + d1 + ", " + d2 + ") = "
                + java.time.temporal.ChronoUnit.DAYS.between(d1, d2) + "   <- 直接、正确");
    }

    private static void row(String old, String now) {
        System.out.printf("  %-41s %s%n", old, now);
    }

    // ------------------------------------------ 新旧互操作
    private static void legacyInterop() throws ParseException {
        System.out.println("\n=== 5. 迁移期的新旧互转（无法一次改完时） ===");

        Date legacy = new Date(1717216215123L);
        System.out.println("  老 -> 新");
        Instant i = legacy.toInstant();
        System.out.println("    date.toInstant()                     = " + i);
        System.out.println("    + atZone(...).toLocalDateTime()      = "
                + i.atZone(ZoneId.of("Asia/Shanghai")).toLocalDateTime());
        System.out.println("    + atZone(...).toLocalDate()          = "
                + i.atZone(ZoneId.of("Asia/Shanghai")).toLocalDate());

        System.out.println("\n  新 -> 老");
        LocalDateTime ldt = LocalDateTime.of(2024, 6, 1, 12, 30, 15);
        Date back = Date.from(ldt.atZone(ZoneId.of("Asia/Shanghai")).toInstant());
        System.out.println("    Date.from(ldt.atZone(zone).toInstant()) = " + back);
        System.out.println("    注意 LocalDateTime -> Date 必须补时区，这是转换代码最常出错的一步");

        System.out.println("\n  java.sql.Date 的两个坑");
        java.sql.Date sqlDate = java.sql.Date.valueOf(LocalDate.of(2024, 6, 1));
        System.out.println("    java.sql.Date.valueOf(LocalDate)  = " + sqlDate);
        System.out.println("    它继承 java.util.Date，但【只有日期部分】，时间被清零");
        try {
            sqlDate.toInstant();
        } catch (UnsupportedOperationException e) {
            System.out.println("    sqlDate.toInstant() -> UnsupportedOperationException   <- 直接抛异常");
        }
        System.out.println("    正确转换 : sqlDate.toLocalDate() = " + sqlDate.toLocalDate());
        System.out.println();
        System.out.println("    所以 ResultSet 里拿到的 java.sql.Date 不能当 java.util.Date 用，");
        System.out.println("    JDBC 4.2+ 直接用 rs.getObject(\"col\", LocalDate.class) 最干净。");

        System.out.println("\n  迁移顺序建议：");
        System.out.println("    1 先把所有 static SimpleDateFormat 换成 DateTimeFormatter（止血，风险最低）");
        System.out.println("    2 再从【新增代码】开始用 java.time，不动老逻辑");
        System.out.println("    3 DTO / 实体类的字段类型最后改，因为会牵连序列化、ORM 映射和前端");
        System.out.println("    4 改一处就补一个测试，尤其是跨月、跨年、月末这些边界");
    }
}
