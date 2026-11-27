import java.time.*;
import java.util.List;

/**
 * DateUtils 的用法演示 + 边界验证。
 */
public class DateUtilsDemo {

    public static void main(String[] args) {
        ranges();
        parsing();
        calculations();
        display();
        designNotes();
    }

    private static void ranges() {
        System.out.println("=== 1. 区间（全部左闭右开） ===");
        LocalDate today = LocalDate.of(2024, 3, 15);        // 周五
        System.out.println("基准日 " + today + " (周五)\n");
        System.out.println("  dayOf       " + DateUtils.dayOf(today) + "  " + DateUtils.dayOf(today).days() + " 天");
        System.out.println("  weekOf      " + DateUtils.weekOf(today) + "  " + DateUtils.weekOf(today).days() + " 天");
        System.out.println("  monthOf     " + DateUtils.monthOf(today) + "  " + DateUtils.monthOf(today).days() + " 天");
        System.out.println("  lastDays(7) " + DateUtils.lastDays(today, 7) + "  " + DateUtils.lastDays(today, 7).days() + " 天");

        System.out.println("\n  contains 的边界行为（Range 是左闭右开）：");
        DateUtils.Range day = DateUtils.dayOf(today);
        for (LocalDateTime t : List.of(
                LocalDateTime.of(2024, 3, 14, 23, 59, 59),
                LocalDateTime.of(2024, 3, 15, 0, 0, 0),
                LocalDateTime.of(2024, 3, 15, 23, 59, 59, 999_999_999),
                LocalDateTime.of(2024, 3, 16, 0, 0, 0))) {
            System.out.printf("    %-32s -> %s%n", t, day.contains(t) ? "在区间内" : "不在");
        }
        System.out.println("    注意 03-15 23:59:59.999999999 在内，03-16 00:00:00 不在 —— 正是我们要的");

        System.out.println("\n  2 月的 monthOf 自动是 29 天（2024 闰年）：");
        System.out.println("    " + DateUtils.monthOf(LocalDate.of(2024, 2, 10))
                + "  " + DateUtils.monthOf(LocalDate.of(2024, 2, 10)).days() + " 天");

        System.out.println("\n  构造非法区间会立刻报错（fail-fast）：");
        try {
            new DateUtils.Range(today.atStartOfDay(), today.atStartOfDay());
        } catch (IllegalArgumentException e) {
            System.out.println("    start == end -> IllegalArgumentException");
        }
        try {
            DateUtils.lastDays(today, 0);
        } catch (IllegalArgumentException e) {
            System.out.println("    lastDays(today, 0) -> IllegalArgumentException");
        }
    }

    private static void parsing() {
        System.out.println("\n=== 2. 解析：失败返回 Optional，不抛异常 ===");
        for (String s : List.of("2024-03-15", " 2024-03-15 ", "2024-3-15", "2024/03/15",
                "20240315", "2024-02-30", "not a date", "")) {
            System.out.printf("  parseDate(%-14s) = %-14s  parseDateLoose = %s%n",
                    "\"" + s + "\"",
                    DateUtils.parseDate(s).map(Object::toString).orElse("empty"),
                    DateUtils.parseDateLoose(s).map(Object::toString).orElse("empty"));
        }
        System.out.println("  parseDate(null) = " + DateUtils.parseDate(null).isPresent());
        System.out.println();
        System.out.println("  注意 \"2024-02-30\" 两种方式都返回 empty —— java.time 严格校验，");
        System.out.println("  不会像 SimpleDateFormat 那样静默进位成 3 月 1 日。");
        System.out.println();
        System.out.println("  为什么返回 Optional 而不是抛异常：");
        System.out.println("    用户输入、Excel 导入、第三方接口的日期字段天生不可信，");
        System.out.println("    调用方几乎总是要处理「格式不对」这个分支。");
        System.out.println("    返回 Optional 让这个分支在类型上可见，不会被忘记。");
    }

    private static void calculations() {
        System.out.println("\n=== 3. 计算 ===");
        LocalDate today = LocalDate.of(2026, 11, 27);

        System.out.println("  age(1990-05-20, " + today + ") = " + DateUtils.age(LocalDate.of(1990, 5, 20), today));
        System.out.println("  age(1990-12-01, " + today + ") = " + DateUtils.age(LocalDate.of(1990, 12, 1), today)
                + "   （生日还没过，少一岁）");
        System.out.println("  age(2026-11-27, " + today + ") = " + DateUtils.age(today, today) + "   （今天出生）");

        System.out.println("\n  闰年 2/29 出生的人，在平年的周岁：");
        LocalDate leapBirth = LocalDate.of(2000, 2, 29);
        for (LocalDate d : List.of(LocalDate.of(2023, 2, 28), LocalDate.of(2023, 3, 1),
                LocalDate.of(2024, 2, 29))) {
            System.out.println("    " + d + " 时 " + DateUtils.age(leapBirth, d) + " 岁");
        }
        System.out.println("    ChronoUnit.YEARS 的口径是「2/28 还没满，3/1 才满」");
        System.out.println("    中国法律口径也是这样，不需要特殊处理");

        System.out.println("\n  remainingDays（用户视角，含今天和到期日）：");
        LocalDate base = LocalDate.of(2024, 3, 15);
        System.out.println("    到期日 2024-03-21 -> 还有 " + DateUtils.remainingDays(base, LocalDate.of(2024, 3, 21)) + " 天");
        System.out.println("    到期日 2024-03-15 -> 还有 " + DateUtils.remainingDays(base, base) + " 天（今天最后一天）");
        System.out.println("    到期日 2024-03-14 -> " + DateUtils.remainingDays(base, LocalDate.of(2024, 3, 14)) + " （已过期，调用方要判 <= 0）");

        System.out.println("\n  周末与顺延：");
        for (LocalDate d : List.of(LocalDate.of(2024, 3, 15), LocalDate.of(2024, 3, 16),
                LocalDate.of(2024, 3, 17), LocalDate.of(2024, 3, 18))) {
            System.out.printf("    %s %s  周末=%-5s  顺延到 %s%n", d,
                    "周" + "一二三四五六日".charAt(d.getDayOfWeek().getValue() - 1),
                    DateUtils.isWeekend(d), DateUtils.nextWorkday(d));
        }

        System.out.println("\n  nthPeriodEnd 避免月末退化（1/31 开通）：");
        LocalDate start = LocalDate.of(2024, 1, 31);
        for (int n = 1; n <= 4; n++) {
            System.out.println("    第 " + n + " 期 " + DateUtils.nthPeriodEnd(start, n));
        }
    }

    private static void display() {
        System.out.println("\n=== 4. 展示 ===");
        Instant now = Instant.parse("2024-03-15T10:00:00Z");
        System.out.println("  基准时刻（UTC）" + now + "，按 Asia/Shanghai 渲染\n");

        System.out.println("  friendly（朋友圈/评论区那种相对时间）：");
        for (Duration ago : List.of(
                Duration.ofSeconds(30), Duration.ofMinutes(5), Duration.ofHours(3),
                Duration.ofHours(20), Duration.ofDays(3), Duration.ofDays(30))) {
            System.out.printf("    %-10s 前 -> %s%n",
                    DateUtils.humanDuration(ago), DateUtils.friendly(now.minus(ago), now, DateUtils.CN));
        }

        System.out.println("\n  humanDuration（任务耗时、视频时长）：");
        for (Duration d : List.of(
                Duration.ZERO, Duration.ofSeconds(45), Duration.ofMinutes(90),
                Duration.ofHours(26), Duration.ofDays(3).plusHours(2).plusMinutes(30))) {
            System.out.printf("    %-14s -> %s%n", d, DateUtils.humanDuration(d));
        }
        System.out.println("    这里用的是 toDaysPart/toHoursPart/toMinutesPart，");
        System.out.println("    如果写成 toDays()+toHours()+toMinutes()，26 小时会显示成「1 天 26 小时 1560 分」");

        System.out.println("\n  格式化：");
        System.out.println("    DATE      " + DateUtils.format(now, DateUtils.CN, DateUtils.DATE));
        System.out.println("    DATE_TIME " + DateUtils.format(now, DateUtils.CN, DateUtils.DATE_TIME));
        System.out.println("    COMPACT   " + DateUtils.format(now, DateUtils.CN, DateUtils.COMPACT) + "   （做文件名、流水号）");
        System.out.println("    ZH        " + DateUtils.format(now, DateUtils.CN, DateUtils.ZH));
        System.out.println("    换时区    " + DateUtils.format(now, ZoneId.of("America/New_York"), DateUtils.DATE_TIME));
    }

    private static void designNotes() {
        System.out.println("\n=== 5. 这个工具类的几个设计取舍 ===");
        System.out.println("  1 formatter 全是 static final");
        System.out.println("     DateTimeFormatter 不可变且线程安全，复用没有任何风险。");
        System.out.println("     这正是它与 SimpleDateFormat 最大的实用差别。");
        System.out.println();
        System.out.println("  2 时区显式传参，不提供「用默认时区」的重载");
        System.out.println("     一旦提供，99% 的调用方都会用那个省事的版本，");
        System.out.println("     等到要出海或者容器时区变了，所有调用点都得查一遍。");
        System.out.println("     当前默认时区是 " + ZoneId.systemDefault() + "，但它不该决定业务结果。");
        System.out.println();
        System.out.println("  3 区间统一用 Range 记录类，而不是返回两个值");
        System.out.println("     构造器里就校验 start < endExclusive，非法区间进不来。");
        System.out.println("     名字叫 endExclusive 而不是 end，读代码的人一眼知道是开区间。");
        System.out.println();
        System.out.println("  4 解析返回 Optional，计算用 IllegalArgumentException");
        System.out.println("     解析外部输入：失败是常态，用 Optional");
        System.out.println("     内部计算（生日晚于今天、n <= 0）：是调用方的 bug，直接抛");
        System.out.println();
        System.out.println("  5 没有 nowXxx() 方法");
        System.out.println("     所有方法都要求传入「今天」或「当前时刻」。");
        System.out.println("     好处是单元测试不用 mock 时钟，直接传固定日期就能断言。");
        System.out.println("     需要的话在 Service 层注入 java.time.Clock：");
        System.out.println("       生产 Clock.system(CN)，测试 Clock.fixed(instant, CN)");
        Clock fixed = Clock.fixed(Instant.parse("2024-03-15T10:00:00Z"), DateUtils.CN);
        System.out.println("       Clock.fixed(...) 下 LocalDate.now(clock) = " + LocalDate.now(fixed));
        System.out.println("       无论什么时候跑，这个值都是 2024-03-15");
    }
}
