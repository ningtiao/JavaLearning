import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

import javax.sql.DataSource;

/**
 * HikariCP 连接池。对应文档第 19.2 节。
 *
 * <p>需要 lib/ 下有 HikariCP 和 slf4j-api 两个 jar，下载方式见 lib/README.md。
 */
public final class DataSourceProvider {

    private static final HikariDataSource DS;

    static {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(DbConfig.url());
        config.setUsername(DbConfig.username());
        config.setPassword(DbConfig.password());

        // --- 池大小 ---
        // 不是越大越好。连接数超过数据库的处理能力后，吞吐反而下降（文档 19.3）
        config.setMaximumPoolSize(10);
        config.setMinimumIdle(2);

        // --- 超时（毫秒）---
        config.setConnectionTimeout(3_000);     // 等不到连接快速失败，不要无限等
        config.setIdleTimeout(600_000);         // 空闲 10 分钟回收
        // maxLifetime 必须小于 MySQL 的 wait_timeout，官方建议至少小 30 秒。
        // 云上的 RDS / 负载均衡器往往比 MySQL 自己的 wait_timeout 更早回收空闲连接，
        // 所以用 29 分钟这个在各种环境下都比较安全的值（文档 19.4）
        config.setMaxLifetime(1_740_000);
        config.setKeepaliveTime(120_000);       // 每 2 分钟 ping 一次空闲连接

        // --- 排障 ---
        // 借出超过 60 秒没归还就打出借出时的调用栈，直接指到泄漏那一行
        config.setLeakDetectionThreshold(60_000);
        config.setPoolName("demo-pool");

        // --- 预编译缓存（HikariCP 官方推荐的 MySQL 配置）---
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
        config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        config.addDataSourceProperty("useServerPrepStmts", "true");

        DS = new HikariDataSource(config);

        // JVM 退出时关池子，否则非 daemon 线程会让进程挂住
        Runtime.getRuntime().addShutdownHook(new Thread(DS::close));
    }

    public static DataSource get() {
        return DS;
    }

    /** 打印池子当前状态，排查时很有用 */
    public static void printPoolState(String stage) {
        var mx = DS.getHikariPoolMXBean();
        System.out.printf("  [%s] 活跃=%d 空闲=%d 总计=%d 等待线程=%d%n",
                stage,
                mx.getActiveConnections(),
                mx.getIdleConnections(),
                mx.getTotalConnections(),
                mx.getThreadsAwaitingConnection());
    }

    private DataSourceProvider() {}
}
