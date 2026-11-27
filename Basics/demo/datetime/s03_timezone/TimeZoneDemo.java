import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.zone.ZoneRules;
import java.util.List;

/**
 * 实战三：时区。
 * <p>
 * 一句话结论：存 UTC，算 UTC，只在【展示给用户的最后一步】转成本地时区。
 * 这块的 bug 特点是本地测试全绿，上线后海外用户报错。
 */
public class TimeZoneDemo {

    public static void main(String[] args) {
        threeLayers();
        storageStrategy();
        theLocalDateTimeTrap();
        dst();
        chinaHistoricalDst();
        apiFormat();
        userTimezoneDisplay();
    }

    // ------------------------------------------------ 三层概念
    private static void threeLayers() {
        System.out.println("=== 1. 先分清三个概念 ===");
        Instant instant = Instant.parse("2024-06-01T00:00:00Z");

        System.out.println("  Instant        " + instant + "        时间线上的一个点，全球唯一");
        System.out.println("  ZonedDateTime  " + instant.atZone(ZoneId.of("Asia/Shanghai")) + "   同一个点在上海的读法");
        System.out.println("                 " + instant.atZone(ZoneId.of("America/New_York")) + "   同一个点在纽约的读法");
        System.out.println("  LocalDateTime  " + instant.atZone(ZoneId.of("Asia/Shanghai")).toLocalDateTime()
                + "            挂钟读数，丢掉了时区");
        System.out.println();
        System.out.println("三个都在描述「同一时刻」，但只有前两个是完整信息。");
        System.out.println("LocalDateTime 单独存在时是【有歧义的】—— 不知道是哪个时区的 08:00。");

        System.out.println("\n同一时刻在各地的本地时间：");
        for (String z : List.of("UTC", "Asia/Shanghai", "Asia/Tokyo", "Europe/London",
                "America/New_York", "America/Los_Angeles")) {
            ZonedDateTime zdt = instant.atZone(ZoneId.of(z));
            System.out.printf("  %-22s %s  偏移 %s%n", z,
                    zdt.format(DateTimeFormatter.ofPattern("MM-dd HH:mm")), zdt.getOffset());
        }
    }

    // ------------------------------------------------ 存储策略
    private static void storageStrategy() {
        System.out.println("\n=== 2. 存储策略：存什么类型 ===");
        System.out.println("  业务含义                    Java 类型         数据库类型");
        System.out.println("  " + "-".repeat(66));
        System.out.println("  事件发生时刻（下单、登录）   Instant           TIMESTAMP / BIGINT 毫秒");
        System.out.println("  生日、入职日、账期           LocalDate         DATE");
        System.out.println("  营业时间 09:00-22:00        LocalTime         TIME");
        System.out.println("  用户选的「本地」时间         LocalDateTime     DATETIME + 另存时区字段");
        System.out.println("  会议时间（需跟随时区规则）   ZonedDateTime     DATETIME + ZoneId 字符串");
        System.out.println();
        System.out.println("MySQL 两种类型的区别（很关键）：");
        System.out.println("  DATETIME   原样存，不做时区转换。读写都按字面值");
        System.out.println("  TIMESTAMP  写入时按连接时区转成 UTC 存，读取时再转回来");
        System.out.println("             范围只到 2038-01-19（32 位秒），且受 time_zone 参数影响");
        System.out.println();
        System.out.println("实战踩坑：应用服务器时区 UTC、数据库连接时区 +08:00，");
        System.out.println("用 TIMESTAMP 字段时数据会整体偏移 8 小时，而且只在跨时区部署后才暴露。");
        System.out.println("所以 JDBC URL 要显式写 serverTimezone / connectionTimeZone，别靠默认值。");
        System.out.println();
        System.out.println("最省心的方案：");
        System.out.println("  字段用 DATETIME(3)，统一存 UTC 时刻，应用层用 Instant 读写。");
        System.out.println("  数据库里看到的永远是 UTC，不依赖任何连接参数，排查问题也直观。");
    }

    // ------------------------------------------------ LocalDateTime 的坑
    private static void theLocalDateTimeTrap() {
        System.out.println("\n=== 3. 用 LocalDateTime 存时刻会错在哪 ===");

        System.out.println("场景：上海和纽约的两个用户同时下单，服务端用 LocalDateTime.now() 记录。\n");

        Instant moment = Instant.parse("2024-06-01T04:00:00Z");
        LocalDateTime shanghaiRecord = moment.atZone(ZoneId.of("Asia/Shanghai")).toLocalDateTime();
        LocalDateTime newYorkRecord = moment.atZone(ZoneId.of("America/New_York")).toLocalDateTime();

        System.out.println("  真实时刻（UTC）    : " + moment);
        System.out.println("  上海节点记录的值    : " + shanghaiRecord);
        System.out.println("  纽约节点记录的值    : " + newYorkRecord);
        System.out.println();
        System.out.println("  两条记录都入库了，现在排序：");
        System.out.println("    shanghaiRecord.isAfter(newYorkRecord) = " + shanghaiRecord.isAfter(newYorkRecord));
        System.out.println("    结论「上海的订单比纽约的晚 12 小时」—— 完全错误，它们是同一时刻");
        System.out.println();
        System.out.println("  换成 Instant：");
        System.out.println("    两个节点记录的值都是 " + moment + "，排序正确，差值为 "
                + Duration.between(moment, moment).toMinutes() + " 分钟");

        System.out.println("\n什么时候 LocalDateTime 才是对的选择：");
        System.out.println("  1 业务本身就是「挂钟时间」—— 比如闹钟设 07:00，");
        System.out.println("    用户飞到另一个时区，还是希望当地 07:00 响");
        System.out.println("  2 排班表、营业时间、课程表这类「与绝对时刻无关」的数据");
        System.out.println("  3 确定单时区运营，且永远不会出海（这个假设经常被打破）");
    }

    // ------------------------------------------------ 夏令时
    private static void dst() {
        System.out.println("\n=== 4. 夏令时（DST）：一年里有两天是畸形的 ===");
        ZoneId ny = ZoneId.of("America/New_York");

        System.out.println("A. 春季「跳表」：2024-03-10 凌晨 02:00 直接跳到 03:00，02:xx 不存在");
        LocalDateTime gap = LocalDateTime.of(2024, 3, 10, 2, 30);
        ZonedDateTime resolved = gap.atZone(ny);
        System.out.println("  LocalDateTime.of(2024,3,10,2,30).atZone(NY)");
        System.out.println("    -> " + resolved + "   <- 被自动推到 03:30，不抛异常！");
        System.out.println("  这意味着「每天 02:30 执行」的定时任务，这一天会被挪到 03:30，");
        System.out.println("  或者在某些实现里【直接不执行】。跨境业务的对账任务常栽在这里。");

        System.out.println("\nB. 秋季「重复」：2024-11-03 凌晨 01:00 回拨，01:xx 出现两次");
        LocalDateTime overlap = LocalDateTime.of(2024, 11, 3, 1, 30);
        System.out.println("  LocalDateTime.of(2024,11,3,1,30) 在纽约对应两个时刻：");
        System.out.println("    atZone 默认取较早的  : " + overlap.atZone(ny) + "   (EDT, -04:00)");
        System.out.println("    withLaterOffsetAtOverlap: " + overlap.atZone(ny).withLaterOffsetAtOverlap()
                + "   (EST, -05:00)");
        System.out.println("  两者相差 " + Duration.between(
                overlap.atZone(ny).toInstant(),
                overlap.atZone(ny).withLaterOffsetAtOverlap().toInstant()).toHours() + " 小时");
        System.out.println("  后果：01:30 的订单可能有两笔「同一时间」的记录，");
        System.out.println("  按 LocalDateTime 做幂等去重会误判为重复订单。");

        System.out.println("\nC. 跨 DST 的「加一天」不等于「加 24 小时」");
        ZonedDateTime before = LocalDateTime.of(2024, 3, 9, 12, 0).atZone(ny);
        System.out.println("  起点            : " + before);
        System.out.println("  plusDays(1)     : " + before.plusDays(1) + "   <- 挂钟仍是 12:00");
        System.out.println("  plus(24 hours)  : " + before.plus(Duration.ofHours(24)) + "   <- 挂钟变成 13:00");
        System.out.println();
        System.out.println("  Period / plusDays  按「日历」走，保持挂钟时间不变");
        System.out.println("  Duration / plusHours 按「物理时间」走，挂钟会偏移");
        System.out.println("  「每天同一时间提醒」要用 plusDays；「24 小时后超时」要用 Duration。");

        System.out.println("\nD. 中国现在不用夏令时，怎么用代码确认？");
        ZoneRules cnRules = ZoneId.of("Asia/Shanghai").getRules();
        ZoneRules nyRules = ny.getRules();
        Instant probe = Instant.parse("2024-06-01T00:00:00Z");

        System.out.println("  别用 isFixedOffset()，它看的是「有史以来」：");
        System.out.println("    Asia/Shanghai.isFixedOffset()    = " + cnRules.isFixedOffset()
                + "   <- 是 false！因为 1986-1991 有过夏令时");
        System.out.println("    America/New_York.isFixedOffset() = " + nyRules.isFixedOffset());
        System.out.println("  这两个都是 false，区分不出来。");
        System.out.println();
        System.out.println("  正确的判断是「当前是否处于夏令时」和「未来有没有切换」：");
        System.out.println("    上海 2024-06-01 是夏令时吗 : " + cnRules.isDaylightSavings(probe));
        System.out.println("    纽约 2024-06-01 是夏令时吗 : " + nyRules.isDaylightSavings(probe));
        System.out.println("    上海下一次时区切换 : " + cnRules.nextTransition(probe) + "   <- null，以后都不会变");
        System.out.println("    纽约下一次时区切换 : " + nyRules.nextTransition(probe));
        System.out.println();
        System.out.println("  纯国内业务因此完全感知不到 DST —— 这正是它上线出海后才爆的原因。");
    }

    // ------------------------------------------------ 中国历史夏令时
    private static void chinaHistoricalDst() {
        System.out.println("\n=== 5. 容易被忽略：中国 1986-1991 实行过夏令时 ===");
        ZoneId cn = ZoneId.of("Asia/Shanghai");

        System.out.println("处理历史数据（老用户生日、档案日期）时会遇到：");
        for (LocalDate d : List.of(
                LocalDate.of(1986, 5, 4), LocalDate.of(1988, 7, 1),
                LocalDate.of(1991, 9, 15), LocalDate.of(1992, 7, 1))) {
            ZonedDateTime z = d.atStartOfDay(cn);
            System.out.printf("  %s 当天 00:00 的偏移 = %s%n", d, z.getOffset());
        }
        System.out.println();
        System.out.println("1986-05-04 当天 02:00 被跳过，那一天只有 23 小时。");
        ZonedDateTime skipped = LocalDateTime.of(1986, 5, 4, 2, 30).atZone(cn);
        System.out.println("  LocalDateTime.of(1986,5,4,2,30).atZone(上海) -> " + skipped);
        System.out.println();
        System.out.println("更早的历史数据偏移更奇怪（1900 年前后上海是 +08:05:43）：");
        System.out.println("  " + LocalDate.of(1900, 1, 1).atStartOfDay(cn));
        System.out.println();
        System.out.println("实战影响：");
        System.out.println("  1 用「天数差 / 86400000」算年龄、工龄，在跨越这些日期时会差一天");
        System.out.println("  2 算年龄务必用 ChronoUnit.YEARS.between(LocalDate, LocalDate)，");
        System.out.println("     纯日期运算不碰时区，天然没有这个问题");
        System.out.println("  3 JDK 的时区数据来自 IANA tzdb，会随小版本更新。");
        System.out.println("     历史偏移甚至可能在升级 JDK 后变化，所以别把计算结果当永久不变的。");
    }

    // ------------------------------------------------ 接口格式
    private static void apiFormat() {
        System.out.println("\n=== 6. 接口传输用什么格式 ===");
        Instant i = Instant.parse("2024-06-01T04:30:15.123Z");

        System.out.println("  方案 A  ISO-8601 带偏移（推荐，可读 + 无歧义）");
        System.out.println("    " + i.atOffset(ZoneOffset.UTC));
        System.out.println("    " + i.atZone(ZoneId.of("Asia/Shanghai")).toOffsetDateTime());
        System.out.println("    前端 new Date(\"2024-06-01T12:30:15.123+08:00\") 可直接解析");

        System.out.println("\n  方案 B  epoch 毫秒（最省事，但不可读）");
        System.out.println("    " + i.toEpochMilli());
        System.out.println("    适合内部服务间调用、日志、消息队列");

        System.out.println("\n  方案 C  \"yyyy-MM-dd HH:mm:ss\" 字符串（最常见，也最容易出问题）");
        System.out.println("    " + i.atZone(ZoneId.of("Asia/Shanghai"))
                .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")));
        System.out.println("    问题：没有时区信息。前后端、多个服务各自按本地时区解析，就会错");
        System.out.println("    如果必须用，就在接口文档里写死「该字段为北京时间」，");
        System.out.println("    并且全链路不允许出现第二个时区");

        System.out.println("\nOffsetDateTime 和 ZonedDateTime 怎么选：");
        System.out.println("  接口传输用 OffsetDateTime —— 只带固定偏移，序列化稳定");
        System.out.println("  存储「未来的本地时间」用 ZonedDateTime —— 它带 ZoneId，");
        System.out.println("  如果某国以后改了时区规则，重新解析能得到正确的新时刻");
        System.out.println();
        System.out.println("  举例：2026 年某国取消夏令时，一场存成 +02:00 偏移的会议会偏 1 小时，");
        System.out.println("  而存成 Europe/Xxx 的会议会自动跟着新规则走。");

        System.out.println("\nJackson 的坑（Spring Boot 项目几乎必踩）：");
        System.out.println("  1 默认把 Instant 序列化成科学计数法的秒数 1.717216215123E9");
        System.out.println("     要加 spring.jackson.serialization.write-dates-as-timestamps=false");
        System.out.println("  2 要引入 jackson-datatype-jsr310 模块，否则 LocalDateTime 序列化成一堆字段");
        System.out.println("  3 @JsonFormat 上的 timezone 属性对 LocalDateTime 无效（它本来就没时区）");
    }

    // ------------------------------------------------ 用户时区展示
    private static void userTimezoneDisplay() {
        System.out.println("\n=== 7. 多时区产品的展示层写法 ===");
        Instant orderTime = Instant.parse("2024-06-01T04:30:00Z");

        System.out.println("数据库里只有一个 Instant : " + orderTime);
        System.out.println("按每个用户自己的时区渲染：\n");

        DateTimeFormatter fmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm (zzz)");
        record User(String name, String zone) { }
        for (User u : List.of(
                new User("张三（北京）", "Asia/Shanghai"),
                new User("Tanaka（东京）", "Asia/Tokyo"),
                new User("John（纽约）", "America/New_York"),
                new User("Emma（伦敦）", "Europe/London"))) {
            System.out.printf("  %-18s %s%n", u.name(),
                    orderTime.atZone(ZoneId.of(u.zone())).format(fmt));
        }

        System.out.println("\n关键做法：");
        System.out.println("  1 用户表加一个 timezone 字段（存 IANA 名称如 Asia/Shanghai，不存 +08:00）");
        System.out.println("  2 存 ZoneId 而不是偏移，这样 DST 自动生效");
        System.out.println("  3 整个后端只用 Instant，转换只发生在 Controller 返回前或模板渲染时");
        System.out.println("  4 绝对不要用 ZoneId.systemDefault() 做业务逻辑 ——");
        System.out.println("     它取的是服务器时区，容器重建、换机房都可能变");

        System.out.println("\n当前环境的默认时区 : " + ZoneId.systemDefault());
        System.out.println("  这个值依赖 JVM 启动参数 user.timezone、系统设置、容器 /etc/localtime");
        System.out.println("  线上建议统一加 -Duser.timezone=UTC，让所有节点行为一致");

        System.out.println("\n「今天」这个概念也依赖时区：");
        Instant edge = Instant.parse("2024-06-01T16:30:00Z");
        System.out.println("  同一时刻 " + edge);
        System.out.println("    在上海是 " + edge.atZone(ZoneId.of("Asia/Shanghai")).toLocalDate() + "（已是第二天）");
        System.out.println("    在纽约是 " + edge.atZone(ZoneId.of("America/New_York")).toLocalDate());
        System.out.println("  所以「今日订单数」必须明确是哪个时区的「今日」，");
        System.out.println("  多时区产品通常固定用一个统一时区出报表，避免口径争议。");
    }
}
