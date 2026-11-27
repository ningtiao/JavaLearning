import java.time.*;
import java.time.temporal.ChronoUnit;
import java.time.temporal.TemporalAdjusters;
import java.util.List;

/**
 * 实战二：订单超时、有效期、续费、定时任务。
 * <p>
 * 核心原则：
 * - 「时刻」用 Instant（存库、算先后、判超时）
 * - 「日期」用 LocalDate（有效期到某天、账期）
 * - 判超时用 Duration，不要自己算毫秒差
 */
public class OrderTimeoutDemo {

    public static void main(String[] args) {
        orderTimeout();
        whyInstantNotMillis();
        couponValidity();
        membershipRenewal();
        installmentPlan();
        nextRunTime();
    }

    record Order(String id, Instant createdAt) { }

    // ------------------------------------------------ 订单超时
    private static void orderTimeout() {
        System.out.println("=== 1. 订单 30 分钟未支付自动关闭 ===");

        Instant now = Instant.parse("2024-03-15T10:00:00Z");
        Duration timeout = Duration.ofMinutes(30);

        List<Order> orders = List.of(
                new Order("A001", now.minus(Duration.ofMinutes(5))),
                new Order("A002", now.minus(Duration.ofMinutes(29).plusSeconds(59))),
                new Order("A003", now.minus(Duration.ofMinutes(30))),
                new Order("A004", now.minus(Duration.ofHours(2)))
        );

        System.out.println("当前时间（UTC）：" + now + "，超时阈值 " + timeout.toMinutes() + " 分钟\n");
        for (Order o : orders) {
            Duration age = Duration.between(o.createdAt(), now);
            Instant expireAt = o.createdAt().plus(timeout);
            boolean expired = !now.isBefore(expireAt);          // now >= expireAt
            System.out.printf("  %s  已创建 %-12s 应于 %s 关闭  -> %s%n",
                    o.id(), human(age), expireAt, expired ? "已超时，关闭" : "仍可支付");
        }
    }

    // ------------------------------------------------ 为什么别用 long
    private static void whyInstantNotMillis() {
        System.out.println("\n  两种判断写法，推荐第二种：");
        System.out.println("    A  Duration.between(createdAt, now).compareTo(timeout) >= 0");
        System.out.println("    B  !now.isBefore(createdAt.plus(timeout))      <- 先算出 expireAt");
        System.out.println("  推荐 B 的理由：expireAt 可以存进数据库并建索引，");
        System.out.println("  关单任务扫 WHERE status=0 AND expire_at <= now 即可，不用全表算差值。");
        System.out.println("  延迟队列、Redis ZSet 过期扫描也都是这个思路。");
        System.out.println();
        System.out.println("  边界要定死：恰好 30 分 00 秒算不算超时？");
        System.out.println("    用 >= 则 A003 超时，用 > 则不超时。");
        System.out.println("    倒计时接口和关单任务必须用同一个判断，否则会出现");
        System.out.println("    「倒计时还剩 0 秒但订单已关」的客诉。");

        System.out.println("\n=== 2. 为什么别用 long 毫秒数自己算 ===");
        System.out.println("老代码：if (System.currentTimeMillis() - createTime > 30 * 60 * 1000)");
        System.out.println();
        System.out.println("  问题 1  魔法数字容易算错，而且 int 相乘会溢出");
        System.out.println("    30 * 24 * 60 * 60 * 1000       = " + (30 * 24 * 60 * 60 * 1000) + "   <- 30 天溢出成负数");
        System.out.println("    Duration.ofDays(30).toMillis() = " + Duration.ofDays(30).toMillis() + "   <- 正确");
        System.out.println("  问题 2  currentTimeMillis() 随系统时钟调整跳变（NTP 校时、运维改时间）");
        System.out.println("  问题 3  看不出单位，review 时分不清是秒还是毫秒");
        System.out.println();
        System.out.println("  Duration 的可读写法：");
        System.out.println("    Duration.ofMinutes(30)          = " + Duration.ofMinutes(30));
        System.out.println("    Duration.ofDays(1).plusHours(2) = " + Duration.ofDays(1).plusHours(2));
        System.out.println("    Duration.parse(\"PT15M\")         = " + Duration.parse("PT15M"));
        System.out.println("    配置文件可直接写 30m，Spring 的 @Value 能自动转 Duration");

        System.out.println("\n  Duration 取值是【截断】不是四舍五入：");
        Duration d = Duration.ofMinutes(150);
        System.out.println("    Duration.ofMinutes(150) = " + d);
        System.out.println("      toHours()       = " + d.toHours() + "    （30 分钟被丢掉）");
        System.out.println("      toMinutes()     = " + d.toMinutes());
        System.out.println("      toHoursPart()   = " + d.toHoursPart() + "    （JDK 9+，取「几小时」那一段）");
        System.out.println("      toMinutesPart() = " + d.toMinutesPart() + "   （取「几分钟」那一段）");
        System.out.println("    展示「2 小时 30 分」要用 Part 系列，用 toHours + toMinutes 会重复计算");
    }

    private static String human(Duration d) {
        if (d.toHours() > 0) {
            return d.toHoursPart() + " 小时 " + d.toMinutesPart() + " 分";
        }
        return d.toMinutesPart() + " 分 " + d.toSecondsPart() + " 秒";
    }

    // ------------------------------------------------ 优惠券有效期
    private static void couponValidity() {
        System.out.println("\n=== 3. 优惠券「有效期 7 天」的三种口径 ===");
        LocalDate today = LocalDate.of(2024, 3, 15);

        System.out.println("口径 A  领取后 7×24 小时（精确到秒）");
        Instant got = Instant.parse("2024-03-15T14:30:00Z");
        System.out.println("  领取 " + got + " -> 失效 " + got.plus(Duration.ofDays(7)));
        System.out.println("  下午领的券 7 天后下午过期，用户容易觉得「不满 7 天」");

        System.out.println("\n口径 B  到第 7 个自然日结束（电商最常用，推荐）");
        LocalDate lastDay = today.plusDays(6);
        System.out.println("  领取日 " + today + " -> 有效至 " + lastDay + " 当日结束");
        System.out.println("  存库的右开边界 : " + lastDay.plusDays(1).atStartOfDay());
        System.out.println("  今天算第 1 天，所以是 plusDays(6) 不是 plusDays(7)");

        System.out.println("\n口径 C  固定到活动结束日（与领取时间无关）");
        LocalDate activityEnd = LocalDate.of(2024, 3, 31);
        System.out.println("  统一 " + activityEnd + " 失效，右开边界 " + activityEnd.plusDays(1).atStartOfDay());

        System.out.println("\n三种口径的失效时刻能差出近一天，直接影响能不能用券、要不要退款。");
        System.out.println("需求写「有效期 N 天」时必须回问清楚是哪一种。");

        System.out.println("\n剩余天数的展示也有坑：");
        LocalDate expire = LocalDate.of(2024, 3, 21);
        System.out.println("  今天 " + today + "，有效期至 " + expire);
        System.out.println("  ChronoUnit.DAYS.between(today, expire) = "
                + ChronoUnit.DAYS.between(today, expire) + "   （数学差值 6）");
        System.out.println("  但用户认为「还有 7 天可用」（含今天和最后一天）");
        System.out.println("  展示要用 between(...) + 1，别直接用差值");
    }

    // ------------------------------------------------ 会员续费
    private static void membershipRenewal() {
        System.out.println("\n=== 4. 会员续费：月末日期会一路退化 ===");
        LocalDate start = LocalDate.of(2024, 1, 31);
        System.out.println("用户 1 月 31 日开通月卡。\n");

        System.out.println("做法 A  在【上次到期日】上 plusMonths(1)   <- 错");
        LocalDate cur = start;
        for (int i = 0; i < 4; i++) {
            LocalDate next = cur.plusMonths(1);
            System.out.println("  " + cur + " -> " + next);
            cur = next;
        }
        System.out.println("  4 个月后变成 " + cur + "，用户每月被少算 1~2 天，误差会累积");

        System.out.println("\n做法 B  始终基于【首次开通日】累加月数   <- 推荐");
        for (int i = 1; i <= 4; i++) {
            System.out.println("  第 " + i + " 期到期 : " + start.plusMonths(i));
        }
        System.out.println("  月末自动对齐到当月最后一天，不会退化");

        System.out.println("\n结论：续费/分期/账期必须存【首次开通日 + 已续期数】，");
        System.out.println("而不是只存「当前到期日」然后反复加一个月 —— 那样既有累积误差，也无法回溯。");
    }

    // ------------------------------------------------ 分期账单
    private static void installmentPlan() {
        System.out.println("\n=== 5. 分期账单：每月 N 号还款 ===");

        LocalDate bill31 = LocalDate.of(2024, 1, 31);
        System.out.println("约定每月 31 号还款，首期 " + bill31 + "：");
        for (int i = 0; i < 6; i++) {
            LocalDate due = bill31.plusMonths(i);
            System.out.printf("  第 %d 期  %s  %s%n", i + 1, due,
                    due.getDayOfMonth() != 31 ? "<- 该月没有 31 号，落到月末" : "");
        }

        System.out.println("\n还款日遇周末顺延：");
        LocalDate due = LocalDate.of(2024, 3, 16);
        System.out.println("  原还款日 " + due + " (" + zhDayOfWeek(due.getDayOfWeek()) + ")");
        LocalDate adjusted = due;
        while (adjusted.getDayOfWeek() == DayOfWeek.SATURDAY
                || adjusted.getDayOfWeek() == DayOfWeek.SUNDAY) {
            adjusted = adjusted.plusDays(1);
        }
        System.out.println("  顺延到   " + adjusted + " (" + zhDayOfWeek(adjusted.getDayOfWeek()) + ")");
        System.out.println();
        System.out.println("但真实的中国法定节假日（春节、国庆、调休上班）无法用算法推导，");
        System.out.println("必须维护一张节假日表。任何「用代码算中国节假日」的方案都是错的。");
        System.out.println("周末顺延只能作为兜底，节假日顺延必须查表。");
    }

    // ------------------------------------------------ 定时任务
    private static void nextRunTime() {
        System.out.println("\n=== 6. 算定时任务的下次执行时间 ===");
        LocalDateTime now = LocalDateTime.of(2024, 3, 15, 14, 30);
        System.out.println("当前 " + now + " (" + zhDayOfWeek(now.getDayOfWeek()) + ")\n");

        LocalDateTime daily = now.toLocalDate().atTime(2, 0);
        if (!daily.isAfter(now)) daily = daily.plusDays(1);
        System.out.println("  每天 02:00      下次 " + daily);

        LocalDateTime weekly = now.with(TemporalAdjusters.nextOrSame(DayOfWeek.MONDAY))
                .withHour(9).withMinute(0).withSecond(0).withNano(0);
        if (!weekly.isAfter(now)) weekly = weekly.plusWeeks(1);
        System.out.println("  每周一 09:00    下次 " + weekly);

        LocalDateTime monthly = now.withDayOfMonth(1).withHour(0)
                .withMinute(0).withSecond(0).withNano(0);
        if (!monthly.isAfter(now)) monthly = monthly.plusMonths(1);
        System.out.println("  每月 1 号 00:00 下次 " + monthly);

        LocalDateTime monthEnd = now.with(TemporalAdjusters.lastDayOfMonth())
                .withHour(23).withMinute(0).withSecond(0).withNano(0);
        if (!monthEnd.isAfter(now)) {
            monthEnd = now.plusMonths(1).with(TemporalAdjusters.lastDayOfMonth()).withHour(23);
        }
        System.out.println("  每月最后一天 23:00  下次 " + monthEnd);

        System.out.println("\n两个要点：");
        System.out.println("  1 必须用 isAfter 判断「今天那个点是否已经过了」，过了就推到下一周期");
        System.out.println("    用 isBefore 或者漏判，任务会在当天重复触发或整体延后一个周期");
        System.out.println("  2 withHour(...).withMinute(0).withSecond(0).withNano(0) 四个都要写");
        System.out.println("    漏掉 withNano(0) 时，now 的纳秒会带进来，");
        System.out.println("    两次计算的结果不相等，去重和幂等判断就失效了");
        System.out.println();
        System.out.println("  真实项目里这类计算交给 Quartz / XXL-Job 的 cron 表达式，");
        System.out.println("  自己算只用于「下次执行时间」的展示，以及补偿任务的区间推导。");
    }

    private static String zhDayOfWeek(DayOfWeek dow) {
        return "周" + "一二三四五六日".charAt(dow.getValue() - 1);
    }
}
