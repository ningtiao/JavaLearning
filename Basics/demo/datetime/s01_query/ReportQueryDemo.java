import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

/**
 * 实战一：统计报表的时间区间查询。
 * <p>
 * 这是后端最高频的日期需求，也是 bug 最多的地方：
 * 区间边界、补零、分组口径、跨月跨年。
 */
public class ReportQueryDemo {

    public static void main(String[] args) {
        halfOpenInterval();
        commonRanges();
        groupByDay();
        fillMissingDays();
        groupByWeekAndMonth();
        periodOverPeriod();
    }

    // ------------------------------------------------ 左闭右开
    private static void halfOpenInterval() {
        System.out.println("=== 1. 区间边界：永远用左闭右开 ===");

        LocalDate day = LocalDate.of(2024, 3, 15);

        LocalDateTime badStart = day.atStartOfDay();
        LocalDateTime badEnd = day.atTime(23, 59, 59);
        LocalDateTime goodStart = day.atStartOfDay();
        LocalDateTime goodEnd = day.plusDays(1).atStartOfDay();

        System.out.println("写法 A（错）: [" + badStart + ", " + badEnd + "]");
        System.out.println("写法 B（对）: [" + goodStart + ", " + goodEnd + ")");
        System.out.println();

        // 一条 23:59:59.500 的数据
        LocalDateTime record = LocalDateTime.of(2024, 3, 15, 23, 59, 59, 500_000_000);
        System.out.println("有一条数据的时间是 " + record);
        System.out.println("  写法 A 能查到吗 : " + (!record.isBefore(badStart) && !record.isAfter(badEnd)));
        System.out.println("  写法 B 能查到吗 : " + (!record.isBefore(goodStart) && record.isBefore(goodEnd)));
        System.out.println();
        System.out.println("数据库的 datetime(3) / timestamp 都能存毫秒，");
        System.out.println("用 23:59:59 做上界，每天都会漏掉最后 1 秒内的数据。");
        System.out.println("写成 23:59:59.999 也不行 —— 微秒精度的字段照样漏。");
        System.out.println();
        System.out.println("SQL 对应写法：");
        System.out.println("  × WHERE created_at BETWEEN ? AND ?        -- BETWEEN 是闭区间");
        System.out.println("  √ WHERE created_at >= ? AND created_at < ?");
    }

    // ------------------------------------------------ 常用区间
    private static void commonRanges() {
        System.out.println("\n=== 2. 常用区间的标准写法 ===");
        LocalDate today = LocalDate.of(2024, 3, 15);        // 周五
        System.out.println("基准日：" + today + " (" + today.getDayOfWeek() + ")\n");

        print("今天", today, today.plusDays(1));
        print("昨天", today.minusDays(1), today);
        print("最近 7 天（含今天）", today.minusDays(6), today.plusDays(1));
        print("本周（周一起）", today.with(DayOfWeek.MONDAY), today.with(DayOfWeek.MONDAY).plusWeeks(1));
        print("上周", today.with(DayOfWeek.MONDAY).minusWeeks(1), today.with(DayOfWeek.MONDAY));
        print("本月", today.withDayOfMonth(1), today.withDayOfMonth(1).plusMonths(1));
        print("上月", today.withDayOfMonth(1).minusMonths(1), today.withDayOfMonth(1));
        print("本季度", today.with(IsoFields.DAY_OF_QUARTER, 1),
                today.with(IsoFields.DAY_OF_QUARTER, 1).plusMonths(3));
        print("本年", today.withDayOfYear(1), today.withDayOfYear(1).plusYears(1));

        System.out.println("\n注意「本月」不要写 plusDays(30)：");
        System.out.println("  2024-02-01.plusMonths(1) = " + LocalDate.of(2024, 2, 1).plusMonths(1) + "   正确");
        System.out.println("  2024-02-01.plusDays(30)  = " + LocalDate.of(2024, 2, 1).plusDays(30) + "   错，多了一天");

        System.out.println("\n「本月最后一天」的两种写法都对，但语义不同：");
        System.out.println("  lastDayOfMonth()           = " + today.with(TemporalAdjusters.lastDayOfMonth())
                + "   （要展示给用户看时用）");
        System.out.println("  withDayOfMonth(1).plusMonths(1) = " + today.withDayOfMonth(1).plusMonths(1)
                + "   （做右开边界时用）");
    }

    private static void print(String label, LocalDate from, LocalDate toExclusive) {
        System.out.printf("  %-20s [%s 00:00:00, %s 00:00:00)   共 %d 天%n",
                label, from, toExclusive, ChronoUnit.DAYS.between(from, toExclusive));
    }

    // ------------------------------------------------ 按天分组
    private static void groupByDay() {
        System.out.println("\n=== 3. 按天分组统计 ===");

        List<Order> orders = mockOrders();
        System.out.println("原始数据 " + orders.size() + " 条（时间是 LocalDateTime）：");
        orders.stream().limit(4).forEach(o -> System.out.println("  " + o));
        System.out.println("  ...");

        // 关键：分组键用 LocalDate，不要用格式化后的字符串
        Map<LocalDate, List<Order>> byDay = orders.stream()
                .collect(Collectors.groupingBy(o -> o.createdAt().toLocalDate(),
                        TreeMap::new, Collectors.toList()));

        System.out.println("\n按天分组：");
        byDay.forEach((d, list) -> System.out.printf("  %s (%s)  %d 单  %d 元%n",
                d, zhDayOfWeek(d.getDayOfWeek()), list.size(),
                list.stream().mapToLong(Order::amount).sum()));

        System.out.println("\n为什么分组键要用 LocalDate 而不是 String：");
        System.out.println("  1 LocalDate 天然可排序，TreeMap 直接有序；字符串只有 yyyy-MM-dd 这种格式才碰巧有序");
        System.out.println("  2 后续还要算「补零」、「同比」，LocalDate 能直接做加减");
        System.out.println("  3 只在最后输出给前端时才格式化成字符串");
    }

    // ------------------------------------------------ 补零
    private static void fillMissingDays() {
        System.out.println("\n=== 4. 补零：没有数据的那天也要出现 ===");
        System.out.println("直接 groupingBy 的结果里，零单的日期会【整行消失】，");
        System.out.println("前端画折线图就会把两个点直接连起来，趋势是错的。\n");

        LocalDate from = LocalDate.of(2024, 3, 11);
        LocalDate toExclusive = LocalDate.of(2024, 3, 18);

        Map<LocalDate, Long> counted = mockOrders().stream()
                .collect(Collectors.groupingBy(o -> o.createdAt().toLocalDate(),
                        Collectors.counting()));

        System.out.println("补零前（只有 " + counted.size() + " 天有数据）：");
        new TreeMap<>(counted).forEach((d, c) -> System.out.println("  " + d + " : " + c));

        // datesUntil 是 JDK 9+ 的方法，直接生成左闭右开的日期流
        System.out.println("\n补零后（固定 " + ChronoUnit.DAYS.between(from, toExclusive) + " 天）：");
        from.datesUntil(toExclusive).forEach(d -> {
            long c = counted.getOrDefault(d, 0L);
            System.out.printf("  %s : %-3d %s%n", d, c, "█".repeat((int) c));
        });

        System.out.println("\n关键 API：from.datesUntil(toExclusive)  —— JDK 9+，天然左闭右开");
        System.out.println("  按步长遍历：from.datesUntil(to, Period.ofWeeks(1))");
        System.out.println("  " + from.datesUntil(toExclusive, Period.ofDays(2)).toList());
    }

    // ------------------------------------------------ 按周/月分组
    private static void groupByWeekAndMonth() {
        System.out.println("\n=== 5. 按周 / 按月分组的口径问题 ===");

        List<Order> orders = mockOrders();

        System.out.println("按月分组用 YearMonth，不要自己拼 \"yyyy-MM\" 字符串：");
        Map<YearMonth, Long> byMonth = orders.stream()
                .collect(Collectors.groupingBy(o -> YearMonth.from(o.createdAt()),
                        TreeMap::new, Collectors.counting()));
        byMonth.forEach((m, c) -> System.out.println("  " + m + " : " + c + " 单"));
        System.out.println("  YearMonth 可比较、可加减（m.plusMonths(1)），还能取 lengthOfMonth()");

        System.out.println("\n按周分组要先定义「周从哪天开始」—— 这是业务口径，不是技术问题：");
        LocalDate sample = LocalDate.of(2024, 12, 30);     // 周一，但属于 2025 年第 1 周
        System.out.println("  样本日期 " + sample + " (" + sample.getDayOfWeek() + ")");
        System.out.println("  ISO 标准（周一起，跨年归属看多数天）：");
        System.out.println("    周数 = " + sample.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
                + "，所属年 = " + sample.get(IsoFields.WEEK_BASED_YEAR));
        System.out.println("    所以它是【2025 年第 1 周】，不是 2024 年第 53 周");
        System.out.println("  如果只按「本周一的日期」当分组键，就没有跨年歧义：");
        System.out.println("    sample.with(DayOfWeek.MONDAY) = " + sample.with(DayOfWeek.MONDAY));

        System.out.println("\n实战建议：");
        System.out.println("  周报的分组键用【当周周一的 LocalDate】，不要用「第几周」");
        System.out.println("  理由：周数需要配合 week-based-year 才能唯一确定，");
        System.out.println("  而「2024-12-30」这个日期本身就是唯一的，前端展示时再拼成「12/30-01/05」");

        Map<LocalDate, Long> byWeek = orders.stream()
                .collect(Collectors.groupingBy(o -> o.createdAt().toLocalDate().with(DayOfWeek.MONDAY),
                        TreeMap::new, Collectors.counting()));
        System.out.println("\n  按周分组结果：");
        byWeek.forEach((monday, c) -> System.out.printf("  %s ~ %s : %d 单%n",
                monday.format(DateTimeFormatter.ofPattern("MM/dd")),
                monday.plusDays(6).format(DateTimeFormatter.ofPattern("MM/dd")), c));
    }

    // ------------------------------------------------ 同比环比
    private static void periodOverPeriod() {
        System.out.println("\n=== 6. 同比 / 环比的区间怎么算 ===");

        LocalDate from = LocalDate.of(2024, 3, 1);
        LocalDate toExclusive = LocalDate.of(2024, 4, 1);
        long days = ChronoUnit.DAYS.between(from, toExclusive);

        System.out.println("本期  : [" + from + ", " + toExclusive + ")  " + days + " 天");

        // 环比：往前推「相同天数」，保证两期长度一致
        System.out.println("\n环比（上一个等长周期）：");
        System.out.println("  做法 A  按天数平移（长度一定相等，推荐做趋势对比）");
        System.out.println("    [" + from.minusDays(days) + ", " + from + ")  "
                + ChronoUnit.DAYS.between(from.minusDays(days), from) + " 天");
        System.out.println("  做法 B  按自然月平移（符合业务直觉，但长度可能不等）");
        System.out.println("    [" + from.minusMonths(1) + ", " + toExclusive.minusMonths(1) + ")  "
                + ChronoUnit.DAYS.between(from.minusMonths(1), toExclusive.minusMonths(1)) + " 天");
        System.out.println("    2 月只有 29 天，3 月有 31 天，直接比总量会得出「3 月增长」的错误结论");
        System.out.println("    所以自然月环比要同时给出【日均】指标");

        System.out.println("\n同比（去年同期）：");
        System.out.println("  [" + from.minusYears(1) + ", " + toExclusive.minusYears(1) + ")  "
                + ChronoUnit.DAYS.between(from.minusYears(1), toExclusive.minusYears(1)) + " 天");

        System.out.println("\n闰年的坑：2 月同比");
        LocalDate feb1 = LocalDate.of(2024, 2, 1);
        System.out.println("  2024-02 : " + YearMonth.of(2024, 2).lengthOfMonth() + " 天（闰年）");
        System.out.println("  2023-02 : " + YearMonth.of(2023, 2).lengthOfMonth() + " 天");
        System.out.println("  直接比总量，2024 年 2 月天生多 3.6% 的量");

        System.out.println("\n2 月 29 日减一年会发生什么：");
        LocalDate feb29 = LocalDate.of(2024, 2, 29);
        System.out.println("  2024-02-29.minusYears(1) = " + feb29.minusYears(1) + "   （被截断到 28 日，不会报错）");
        System.out.println("  所以「去年今日」这种功能在 2/29 会出现两天映射到同一天的情况");
    }

    // ------------------------------------------------ 辅助
    record Order(long id, LocalDateTime createdAt, long amount) {
        @Override
        public String toString() {
            return "Order{id=" + id + ", createdAt=" + createdAt + ", amount=" + amount + "}";
        }
    }

    private static List<Order> mockOrders() {
        // 固定数据，保证输出可复现。注意 3/13 和 3/16 刻意没有数据
        int[][] data = {
                {11, 9, 120}, {11, 14, 300}, {11, 21, 88},
                {12, 10, 500}, {12, 23, 60},
                {14, 8, 999}, {14, 12, 150}, {14, 15, 220}, {14, 19, 310},
                {15, 11, 400}, {15, 23, 75},
                {17, 20, 180},
        };
        List<Order> list = new ArrayList<>();
        long id = 1000;
        for (int[] d : data) {
            list.add(new Order(id++, LocalDateTime.of(2024, 3, d[0], d[1], 30), d[2]));
        }
        return list;
    }

    private static String zhDayOfWeek(DayOfWeek dow) {
        return "周" + "一二三四五六日".charAt(dow.getValue() - 1);
    }
}
