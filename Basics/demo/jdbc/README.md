# MySQL 与 JDBC 配套代码

对应文档：[Java 基础之 MySQL 与 JDBC](../../Java基础之MySQL与JDBC.md)

目录编号和文档章节号一一对应（`s12_connect` = 第 12 节）。

> ⚠️ 和本仓库其他 demo 不同，这一个**需要一个可用的 MySQL 和一个驱动 jar**。
> 文档里贴的输出都是「示意输出」，按 MySQL 8.4 与 Connector/J 的既定行为推导，
> 没有在作者机器上实际执行。按下面的步骤跑一遍就能拿到你自己环境的真实输出。

---

## 一、环境准备

### 1. 一个能连上的 MySQL

```bash
mysql --version                       # 确认客户端存在
mysql -u root -p -e "SELECT VERSION()"   # 确认服务端能连上
```

没有的话：`brew install mysql && brew services start mysql`。

### 2. 建库建表、灌测试数据

```bash
cd demo/jdbc
mysql -u root -p < sql/schema.sql      # 建 java_basics 库和 users / orders 两张表
mysql -u root -p < sql/seed.sql        # 7 个用户、9 笔订单
```

脚本只创建 `java_basics` 这一个库，不会碰你已有的任何库。两个脚本都可以反复执行。

### 3. 下驱动 jar

见 [`lib/README.md`](lib/README.md)。最少只要一个：

```bash
cd lib
curl -O https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/26.10.0/mysql-connector-j-26.10.0.jar
cd ..
```

第 19、20 节的连接池示例还要 HikariCP 和 slf4j-api 两个 jar。

### 4. 填数据库密码

```bash
cp db.properties.example db.properties
# 编辑 db.properties，把 jdbc.password 改成你的密码
```

`db.properties` 已经在 `.gitignore` 里，不会被提交。

---

## 二、编译和运行

### 第 12～18 节（只要驱动 jar）

```bash
cd demo/jdbc

javac -encoding UTF-8 -d build \
  common/*.java s12_connect/*.java s13_prepared/*.java s14_crud/*.java \
  s15_resultset/*.java s16_resource/*.java s17_tx/*.java s18_batch/*.java

java -cp 'lib/*:build:.' ConnectDemo
```

### 第 19～20 节（还要 HikariCP + slf4j）

```bash
javac -encoding UTF-8 -cp 'lib/*' -d build \
  common/*.java s19_pool/*.java s20_dao/*.java

java -cp 'lib/*:build:.' DaoDemo
```

### 一次编译全部

```bash
javac -encoding UTF-8 -cp 'lib/*' -d build $(find common s1* s2* -name '*.java')
java -cp 'lib/*:build:.' DaoDemo
```

**两个容易踩的点：**

1. **`'lib/*'` 必须加单引号。** 不加的话 zsh 会先把 `*` 展开成文件名列表，classpath 就错了。
2. **`-cp` 里最后那个 `.`** 是为了让程序能从当前目录（`demo/jdbc/`）找到 `db.properties`。
   在 `build/` 里运行的话 `DbConfig` 也会往上一级找，所以两种方式都行。

---

## 三、程序清单

| 目录 | 程序 | 演示什么 | 对应章节 |
|---|---|---|---|
| `common` | `DbConfig` | 从 `db.properties` 读配置，密码不写在代码里 | 12.3 |
| | `Db` | 共用的小工具：开连接、打印结果集、查余额 | 15.5 |
| `s12_connect` | `ConnectDemo` | 建连接耗时、版本信息、**JVM 与 MySQL 时区对照** | 12.4 |
| `s13_prepared` | `SqlInjectionDemo` | **用 `Statement` 真的打穿一次登录**，再换 `PreparedStatement`；白名单排序；`IN` 动态占位符 | 13 |
| `s14_crud` | `CrudDemo` | `getGeneratedKeys` 拿自增主键；**`executeUpdate` 返回 0 不等于没命中**；用影响行数做状态流转 | 14 |
| `s15_resultset` | `NullTrapDemo` | **`getInt` 把 NULL 读成 0**；`wasNull` 的顺序敏感性；`NOT IN` 碰 NULL 返回空 | 15.4 |
| | `TypeMappingDemo` | `DATETIME`↔`LocalDateTime`；`BigDecimal` 的三个坑；`ResultSetMetaData` | 15.3 / 15.5 |
| `s16_resource` | `ResourceDemo` | try-with-resources 的关闭顺序与被抑制异常；循环里复用 `PreparedStatement`；连接数指标 | 16 |
| `s17_tx` | `TransferDemo` | 转账：**扣款成功了但整体回滚**，钱不会消失 | 17.2 |
| | `SavepointDemo` | `rollback(sp)` 部分回滚 vs `rollback()` 整体回滚 | 17.3 |
| | `IsolationDemo` | 两条连接复现不可重复读；**快照读 vs 当前读导致的丢失更新** | 17.4 |
| `s18_batch` | `BatchPerf` | 四种批量插入写法横评（外加手拼多值作对照）；`rewriteBatchedStatements` 的真实影响；`BatchUpdateException` | 18 |
| `s19_pool` | `DataSourceProvider` | HikariCP 配置，每一项都有注释说明为什么是这个值 | 19.2 |
| | `PoolVsNewPerf` | 池化 vs 每次新建连接的耗时对比 | 19.1 |
| `s20_dao` | `RowMapper` / `User` | 行映射只写一次；`record` + 包装类型 | 20.2 |
| | `DataAccessException` | 把受检的 `SQLException` 包成运行时异常 | 20.3 |
| | `DbUtil` | 迷你 JdbcTemplate：查询、事务模板、**死锁重试**、拒绝不带 `WHERE` 的全表操作 | 20.3 / 21 |
| | `UserDao` | 每个查询方法 1 行；分页带唯一列兜底；按 id 顺序加锁避免死锁 | 20.4 |
| | `DaoDemo` | 把前面所有东西串起来跑一遍 | 20.5 |

---

## 四、数据安全

所有示例都遵守两条规矩：

1. **只动 `java_basics` 库**，不碰其他库。
2. **自己造的测试数据自己清**。`CrudDemo`、`SavepointDemo`、`BatchPerf`、`DaoDemo`
   会在结尾删掉自己插入的行、还原改动过的余额，所以都可以反复运行。
   测试数据的标识：用户名 `*_demo`、订单号 `SP_DEMO*` / `BATCH_*`。

`BatchPerf` 会插入 5 万行（5 种写法 × 1 万行，每轮前先清空），跑完全部删掉。
磁盘紧张的话把 `ROWS` 调小。

想完全重置：

```bash
mysql -u root -p < sql/schema.sql && mysql -u root -p < sql/seed.sql
```

---

## 五、跑不起来？

| 报错 | 原因 | 怎么办 |
|---|---|---|
| `找不到 db.properties` | 没复制配置文件 | `cp db.properties.example db.properties` 并填密码 |
| `No suitable driver found for jdbc:mysql://...` | classpath 里没有驱动 jar | 检查 `lib/*.jar`，确认 `-cp 'lib/*:build:.'` 带了单引号 |
| `ClassNotFoundException: com.mysql.cj.jdbc.Driver` | 同上 | 同上 |
| `Communications link failure` | MySQL 没启动 / 端口不对 | 先用 `mysql -u root -p` 确认服务端正常 |
| `Public Key Retrieval is not allowed` | `caching_sha2_password` + 未加密连接 | URL 里要有 `allowPublicKeyRetrieval=true` |
| `Access denied for user` | 密码错；或账号用的 `mysql_native_password` 在 8.4 上默认不加载 | 核对密码；把账号改成 `caching_sha2_password` |
| `Table 'java_basics.users' doesn't exist` | 没建表 | `mysql -u root -p < sql/schema.sql` |
| `没有测试数据` | 没灌数据 | `mysql -u root -p < sql/seed.sql` |
| `ClassNotFoundException: com.zaxxer.hikari.HikariConfig` | 跑第 19/20 节但没下 HikariCP | 见 `lib/README.md` |
| `SLF4J: Failed to load class ... StaticLoggerBinder` | 只是警告，不影响功能 | 想消掉就下 `slf4j-simple` |
