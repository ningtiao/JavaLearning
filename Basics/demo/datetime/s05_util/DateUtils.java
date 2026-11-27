import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Optional;

/**
 * 实战五：可以直接抄进项目的日期工具类。
 * <p>
 * 设计原则：
 * 1 所有 formatter 都是静态常量（DateTimeFormatter 线程安全）
 * 2 时区显式传入，不用 ZoneId.systemDefault() 做业务逻辑
 * 3 区间方法一律返回左闭右开
 * 4 解析失败返回 Optional，不抛异常给调用方
 */
public final class DateUtils {

    private DateUtils() { }

    public static final ZoneId CN = ZoneId.of("Asia/Shanghai");

    public static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("yyyy-MM-dd");
    public static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    public static final DateTimeFormatter COMPACT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    public static final DateTimeFormatter ZH = DateTimeFormatter.ofPattern("yyyy年M月d日");

    /** 左闭右开的时间区间 */
    public record Range(LocalDateTime start, LocalDateTime endExclusive) {
        public Range {
            if (!start.isBefore(endExclusive)) {
                throw new IllegalArgumentException("start 必须早于 endExclusive: " + start + " ~ " + endExclusive);
            }
        }

        public boolean contains(LocalDateTime t) {
            return !t.isBefore(start) && t.isBefore(endExclusive);
        }

        public long days() {
            return ChronoUnit.DAYS.between(start, endExclusive);
        }

        @Override
        public String toString() {
            return "[" + start.format(DATE_TIME) + ", " + endExclusive.format(DATE_TIME) + ")";
        }
    }

    // ---------------------------------------------------------- 区间

    public static Range dayOf(LocalDate d) {
        return new Range(d.atStartOfDay(), d.plusDays(1).atStartOfDay());
    }

    public static Range monthOf(LocalDate d) {
        LocalDate first = d.withDayOfMonth(1);
        return new Range(first.atStartOfDay(), first.plusMonths(1).atStartOfDay());
    }

    /** 本周，周一为第一天 */
    public static Range weekOf(LocalDate d) {
        LocalDate monday = d.with(DayOfWeek.MONDAY);
        return new Range(monday.atStartOfDay(), monday.plusWeeks(1).atStartOfDay());
    }

    /** 最近 n 天，含今天 */
    public static Range lastDays(LocalDate today, int n) {
        if (n <= 0) {
            throw new IllegalArgumentException("n 必须为正数: " + n);
        }
        return new Range(today.minusDays(n - 1L).atStartOfDay(), today.plusDays(1).atStartOfDay());
    }

    // ---------------------------------------------------------- 解析

    /** 解析失败返回 empty，不抛异常 */
    public static Optional<LocalDate> parseDate(String s) {
        if (s == null || s.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDate.parse(s.trim(), DATE));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    /** 宽松解析：依次尝试多种常见格式 */
    public static Optional<LocalDate> parseDateLoose(String s) {
        if (s == null || s.isBlank()) {
            return Optional.empty();
        }
        String v = s.trim();
        for (DateTimeFormatter f : List.of(
                DATE,
                DateTimeFormatter.ofPattern("yyyy/MM/dd"),
                DateTimeFormatter.ofPattern("yyyyMMdd"),
                DateTimeFormatter.ofPattern("yyyy.MM.dd"),
                DateTimeFormatter.ofPattern("yyyy-M-d"))) {
            try {
                return Optional.of(LocalDate.parse(v, f));
            } catch (DateTimeParseException ignored) {
                // 继续尝试下一种
            }
        }
        return Optional.empty();
    }

    // ---------------------------------------------------------- 计算

    /** 周岁，按生日是否已过判断 */
    public static int age(LocalDate birthday, LocalDate today) {
        if (birthday.isAfter(today)) {
            throw new IllegalArgumentException("生日不能晚于今天");
        }
        return (int) ChronoUnit.YEARS.between(birthday, today);
    }

    /** 用户视角的「剩余天数」，含今天和到期日 */
    public static long remainingDays(LocalDate today, LocalDate expireDay) {
        return ChronoUnit.DAYS.between(today, expireDay) + 1;
    }

    public static boolean isWeekend(LocalDate d) {
        DayOfWeek w = d.getDayOfWeek();
        return w == DayOfWeek.SATURDAY || w == DayOfWeek.SUNDAY;
    }

    /** 跳过周末往后顺延（真实节假日必须查表，这里只处理周末） */
    public static LocalDate nextWorkday(LocalDate d) {
        LocalDate r = d;
        while (isWeekend(r)) {
            r = r.plusDays(1);
        }
        return r;
    }

    public static LocalDate lastDayOfMonth(LocalDate d) {
        return d.with(TemporalAdjusters.lastDayOfMonth());
    }

    /** 固定基准日的第 n 期到期日，避免月末退化 */
    public static LocalDate nthPeriodEnd(LocalDate firstStart, int n) {
        return firstStart.plusMonths(n);
    }

    // ---------------------------------------------------------- 转换

    public static Instant toInstant(LocalDateTime t, ZoneId zone) {
        return t.atZone(zone).toInstant();
    }

    public static LocalDateTime toLocal(Instant i, ZoneId zone) {
        return i.atZone(zone).toLocalDateTime();
    }

    public static String format(Instant i, ZoneId zone, DateTimeFormatter f) {
        return i.atZone(zone).format(f);
    }

    // ---------------------------------------------------------- 展示

    /** 友好时间：刚刚 / 5 分钟前 / 昨天 14:30 / 2024-03-01 */
    public static String friendly(Instant target, Instant now, ZoneId zone) {
        Duration d = Duration.between(target, now);
        if (d.isNegative()) {
            return format(target, zone, DATE_TIME);
        }
        if (d.toMinutes() < 1) {
            return "刚刚";
        }
        if (d.toHours() < 1) {
            return d.toMinutes() + " 分钟前";
        }
        LocalDate targetDay = target.atZone(zone).toLocalDate();
        LocalDate nowDay = now.atZone(zone).toLocalDate();
        long dayDiff = ChronoUnit.DAYS.between(targetDay, nowDay);
        if (dayDiff == 0) {
            return d.toHours() + " 小时前";
        }
        if (dayDiff == 1) {
            return "昨天 " + target.atZone(zone).format(DateTimeFormatter.ofPattern("HH:mm"));
        }
        if (dayDiff < 7) {
            return dayDiff + " 天前";
        }
        return format(target, zone, DATE);
    }

    /** 时长可读化：1 天 2 小时 3 分 */
    public static String humanDuration(Duration d) {
        if (d.isZero()) {
            return "0 秒";
        }
        StringBuilder sb = new StringBuilder();
        if (d.toDaysPart() > 0) sb.append(d.toDaysPart()).append(" 天 ");
        if (d.toHoursPart() > 0) sb.append(d.toHoursPart()).append(" 小时 ");
        if (d.toMinutesPart() > 0) sb.append(d.toMinutesPart()).append(" 分 ");
        if (d.toSecondsPart() > 0) sb.append(d.toSecondsPart()).append(" 秒");
        return sb.toString().trim();
    }
}
