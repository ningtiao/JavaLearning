# Java 基础之 MySQL 与 JDBC

> 本文分两部分：
>
> - **第一部分（MySQL 本身）**：为什么要用数据库、装和连、建库建表、数据类型怎么选、约束、增删改查、聚合分组、多表 JOIN、索引与事务
> - **第二部分（Java 操作数据库）**：JDBC 架构、连接 URL、`PreparedStatement` 与 SQL 注入、`ResultSet` 类型映射、资源管理、事务、批处理、连接池、DAO 分层
>
> 一句话：**SQL 参数永远用 `?` 占位符交给 `PreparedStatement`，连接永远从连接池拿，事务永远 `try/catch` 包起来显式 `rollback`，时间永远用 `LocalDateTime` 不用 `java.util.Date`。**
>
> 配套可运行代码：[`demo/jdbc/`](demo/jdbc/README.md)，目录编号与本文章节号一一对应。

---

## ⚠️ 关于本文的输出

和本系列其他几篇不同，**本文里的 SQL 结果集和 Java 程序输出都是「示意输出」**，按 MySQL 8.4 与 Connector/J 的既定行为推导并手工对齐，**没有在本机实际执行**（不去动本地已有的数据库）。凡是输出块都标了 `-- 示意输出` 或 `// 示意输出`。

真正实测到的只有环境信息这一项：

```
$ java -version
java version "21.0.11" 2026-04-21 LTS

$ mysql --version
mysql  Ver 8.4.11 for macos15 on x86_64 (MySQL Community Server - GPL)

mysql> SELECT VERSION();
+-----------+
| VERSION() |
+-----------+
| 8.4.11    |
+-----------+

mysql> SELECT @@character_set_server, @@collation_server, @@time_zone, @@transaction_isolation;
+------------------------+---------------------+-------------+-------------------------+
| @@character_set_server | @@collation_server  | @@time_zone | @@transaction_isolation |
+------------------------+---------------------+-------------+-------------------------+
| utf8mb4                | utf8mb4_general_ci  | +08:00      | REPEATABLE-READ         |
+------------------------+---------------------+-------------+-------------------------+
```

想要全文改成实测输出，按 [`demo/jdbc/README.md`](demo/jdbc/README.md) 跑一遍即可，所有示例都是完整可运行的（**全部 20 个源文件已通过 `javac` 编译检查**，JDK 21.0.11 / HikariCP 7.1.0；仅做了类型检查，没有连库运行）。

另外：**正文里的代码片段省略了 import，有些也为了讲解做了简化**（比如把辅助方法内联进来）。完整可运行的版本在 `demo/jdbc/` 对应目录里，两者逻辑一致。

---

## 目录

**第一部分：MySQL**

1. [为什么需要数据库](#1-为什么需要数据库)
2. [装好、连上、别一开始就埋坑](#2-装好连上别一开始就埋坑)
3. [库与表：DDL 四件事](#3-库与表ddl-四件事)
4. [数据类型怎么选](#4-数据类型怎么选)
5. [约束：把规则交给数据库](#5-约束把规则交给数据库)
6. [DML：增、改、删](#6-dml增改删)
7. [DQL：查询是重头戏](#7-dql查询是重头戏)
8. [聚合与分组](#8-聚合与分组)
9. [多表查询：JOIN 与子查询](#9-多表查询join-与子查询)
10. [索引与事务](#10-索引与事务)

**第二部分：Java 操作数据库（JDBC）**

11. [JDBC 是什么：五个接口撑起一切](#11-jdbc-是什么五个接口撑起一切)
12. [第一个连接：驱动与 URL](#12-第一个连接驱动与-url)
13. [PreparedStatement 与 SQL 注入](#13-preparedstatement-与-sql-注入)
14. [增删改查四件事](#14-增删改查四件事)
15. [ResultSet 与类型映射](#15-resultset-与类型映射)
16. [资源管理：连接泄漏是怎么发生的](#16-资源管理连接泄漏是怎么发生的)
17. [事务：Java 端怎么控制](#17-事务java-端怎么控制)
18. [批处理：一万条插入的四种写法](#18-批处理一万条插入的四种写法)
19. [连接池：为什么不能每次 new](#19-连接池为什么不能每次-new)
20. [工程化：手写一个迷你 JdbcTemplate](#20-工程化手写一个迷你-jdbctemplate)

**收尾**

21. [常见坑清单](#21-常见坑清单)
22. [选型对比：JDBC / JdbcTemplate / MyBatis / JPA](#22-选型对比jdbc--jdbctemplate--mybatis--jpa)
23. [速查表与练习题](#23-速查表与练习题)
24. [附录：Maven 版依赖](#24-附录maven-版依赖)
25. [一句话总结](#25-一句话总结)

---

# 第一部分：MySQL

## 1. 为什么需要数据库

上一篇 [Java 基础之文件读取](Java基础之文件读取.md) 讲了怎么把数据存进文件、读出来。那为什么不干脆用文件存业务数据？

假设用 CSV 存用户表，你立刻会遇到四个问题：

| 问题 | 文件方案 | 数据库方案 |
|---|---|---|
| **查找** | 找 `username='alice'` 要从头扫到尾，10 万行扫 10 万行 | 建索引后走 B+ 树，10 万行只读 3 次磁盘页 |
| **并发写** | 两个线程同时追加，内容互相覆盖；自己加锁又会把吞吐压到 1 | 行级锁 + MVCC，不同行互不阻塞 |
| **改一行** | 改第 5 行的一个字段，要把整个文件重写一遍 | `UPDATE ... WHERE id=5`，只动那一行 |
| **一半失败** | 扣款写成功、加款写失败，钱凭空消失，没法回退 | 事务，`ROLLBACK` 一键回到操作前 |

所以结论很直白：**配置、日志、导入导出用文件；业务数据用数据库**。

本文用 MySQL，因为它是国内 Java 岗最常见的组合。概念（SQL、事务、索引、JDBC）在 PostgreSQL / Oracle 上是通用的，只有具体语法和少数行为有差异。

---

## 2. 装好、连上、别一开始就埋坑

### 2.1 macOS 上装 MySQL

```bash
# 方式一：Homebrew（最省事）
brew install mysql
brew services start mysql          # 开机自启
mysql -u root                      # 初始没密码

# 方式二：免安装 tar 包（不需要 sudo，想放哪放哪）
# 从 https://dev.mysql.com/downloads/mysql/ 下 macOS 的 tar.gz，解压后
bin/mysqld --initialize-insecure --basedir=... --datadir=...
bin/mysqld_safe --defaults-file=my.cnf &
```

装完先改密码：

```sql
ALTER USER 'root'@'localhost' IDENTIFIED BY '你的密码';
```

### 2.2 连上去

```bash
mysql -u root -p                        # 回车后输密码，不要写在命令行里
mysql -u root -p -h 127.0.0.1 -P 3306   # 显式指定主机端口
mysql -u root -p java_basics            # 直接进某个库
```

常用元命令：

| 命令 | 作用 |
|---|---|
| `SHOW DATABASES;` | 列出所有库 |
| `USE java_basics;` | 切换当前库 |
| `SHOW TABLES;` | 列出当前库的表 |
| `DESC users;` | 看表结构 |
| `SHOW CREATE TABLE users\G` | 看建表语句原文（`\G` 竖排显示） |
| `exit` / `\q` | 退出 |

### 2.3 开局先确认三件事

这三项配置错了，后面会以"中文乱码""时间差 8 小时""Java 连不上"的形式找上你。先查清楚：

```sql
SHOW VARIABLES LIKE 'character_set_server';
SHOW VARIABLES LIKE 'collation_server';
SELECT @@time_zone, NOW();
```

**① 字符集必须是 `utf8mb4`，不能是 `utf8`**

MySQL 里的 `utf8` 是个历史错误，它其实是 `utf8mb3` —— 一个字符最多 3 字节，**存不了 emoji，也存不了部分生僻汉字**（「𠮷」「𪚥」这类四字节字符）。写进去会直接报 `Incorrect string value`。

```ini
# my.cnf
[mysqld]
character-set-server = utf8mb4
collation-server     = utf8mb4_0900_ai_ci
```

排序规则（collation）选哪个：

| collation | 说明 |
|---|---|
| `utf8mb4_0900_ai_ci` | MySQL 8.0+ 默认，基于 Unicode 9.0，**推荐** |
| `utf8mb4_general_ci` | 老项目常见，比较快但 Unicode 规则不全 |
| `utf8mb4_bin` | 区分大小写，适合存 token、哈希值 |

`ai` = accent insensitive（不分重音），`ci` = case insensitive（不分大小写）。所以默认配置下 `'alice' = 'ALICE'` 为真，这一点在做唯一键校验时要想到。

**② 时区显式设成 `+08:00`**

```ini
[mysqld]
default-time-zone = '+08:00'
```

不设的话 MySQL 用系统时区，而容器里的系统时区常常是 UTC，于是 `DATETIME` 字段存进去取出来差 8 小时。这个坑第 21 节还会从 Java 端再讲一遍，因为它需要**两端同时设对**才算解决。

**③ MySQL 8.4 的认证方式变了**

从 MySQL 8.0.4 起默认认证插件就是 `caching_sha2_password`；到了 **8.4，老的 `mysql_native_password` 插件虽然还编在服务器里，但默认不加载**，要用必须启动时加 `--mysql-native-password=ON`（或写进 `my.cnf`）；MySQL 9.0 则彻底移除了它（见 [MySQL 8.4 参考手册 · Native Pluggable Authentication](https://dev.mysql.com/doc/refman/8.4/en/native-pluggable-authentication.html)）。

这件事的后果是：**老教程里那套 `useSSL=false` + 老驱动的连接写法，在 8.4 上会直接认证失败**。正确做法是升级驱动（见第 12 节），不是去把服务器退回老插件。

> 内容已改写以符合授权要求。

---

## 3. 库与表：DDL 四件事

DDL（Data Definition Language）就是建、改、删、看结构这四件事。

### 3.1 建库

```sql
CREATE DATABASE IF NOT EXISTS java_basics
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_0900_ai_ci;

USE java_basics;
```

`IF NOT EXISTS` 让脚本可以重复执行而不报错 —— 初始化脚本一定要加。字符集写在建库语句里，这样库里新建的表默认就继承它，不用每张表都写。

### 3.2 建表

本文全程用这两张表。完整脚本在 [`demo/jdbc/sql/schema.sql`](demo/jdbc/sql/schema.sql)。

```sql
CREATE TABLE users (
  id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  username    VARCHAR(50)   NOT NULL                COMMENT '登录名，唯一',
  password    VARCHAR(100)  NOT NULL                COMMENT '密码哈希，不存明文',
  nickname    VARCHAR(50)       NULL                COMMENT '昵称，可为空',
  age         INT               NULL                COMMENT '年龄，可为空',
  balance     DECIMAL(12,2) NOT NULL DEFAULT 0.00   COMMENT '余额，分两位',
  city        VARCHAR(30)       NULL                COMMENT '城市',
  status      TINYINT       NOT NULL DEFAULT 1      COMMENT '1 启用 0 禁用',
  created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP
                                     ON UPDATE CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username),
  KEY idx_city_age (city, age)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COMMENT = '用户表';

CREATE TABLE orders (
  id          BIGINT        NOT NULL AUTO_INCREMENT,
  order_no    VARCHAR(32)   NOT NULL              COMMENT '业务单号',
  user_id     BIGINT        NOT NULL              COMMENT '下单用户',
  amount      DECIMAL(12,2) NOT NULL              COMMENT '金额',
  status      VARCHAR(16)   NOT NULL DEFAULT 'CREATED' COMMENT 'CREATED/PAID/CANCELLED',
  paid_at     DATETIME          NULL              COMMENT '支付时间，未付为 NULL',
  created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_no (order_no),
  KEY idx_user_created (user_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COMMENT = '订单表';
```

几个值得解释的写法：

- **`ENGINE = InnoDB`**：支持事务和行级锁，是 MySQL 5.5 以后的默认值。老项目里偶尔还能看到 `MyISAM`，它不支持事务，见到就该考虑换掉。
- **`updated_at ... ON UPDATE CURRENT_TIMESTAMP`**：这一行 `UPDATE` 时数据库自动把时间刷新，Java 代码里就不用每次手动 set。
- **`PRIMARY KEY` vs `UNIQUE KEY` vs `KEY`**：主键只能一个且非空；唯一键保证不重复、可以有（一个）NULL；`KEY` 就是普通索引，只为查得快，不保证唯一。
- **`uk_` / `idx_` 前缀**：约定俗成的命名，看名字就知道是唯一键还是普通索引。

### 3.3 看结构

```sql
DESC users;
```

```
-- 示意输出
+------------+---------------+------+-----+-------------------+-----------------------------+
| Field      | Type          | Null | Key | Default           | Extra                       |
+------------+---------------+------+-----+-------------------+-----------------------------+
| id         | bigint        | NO   | PRI | NULL              | auto_increment              |
| username   | varchar(50)   | NO   | UNI | NULL              |                             |
| password   | varchar(100)  | NO   |     | NULL              |                             |
| nickname   | varchar(50)   | YES  |     | NULL              |                             |
| age        | int           | YES  |     | NULL              |                             |
| balance    | decimal(12,2) | NO   |     | 0.00              |                             |
| city       | varchar(30)   | YES  | MUL | NULL              |                             |
| status     | tinyint       | NO   |     | 1                 |                             |
| created_at | datetime      | NO   |     | CURRENT_TIMESTAMP | DEFAULT_GENERATED           |
| updated_at | datetime      | NO   |     | CURRENT_TIMESTAMP | DEFAULT_GENERATED on update |
+------------+---------------+------+-----+-------------------+-----------------------------+
```

`Key` 列的三个值：`PRI` 主键、`UNI` 唯一键、`MUL` 索引的第一列（允许重复）。`city` 是 `idx_city_age` 的第一列，所以显示 `MUL`。

### 3.4 改表与删表

```sql
ALTER TABLE users ADD COLUMN email VARCHAR(100) NULL COMMENT '邮箱';
ALTER TABLE users MODIFY COLUMN nickname VARCHAR(80) NULL;      -- 改类型
ALTER TABLE users CHANGE COLUMN email mail VARCHAR(100) NULL;   -- 改名字（要重写类型）
ALTER TABLE users DROP COLUMN mail;
ALTER TABLE users ADD INDEX idx_status (status);
ALTER TABLE users DROP INDEX idx_status;
```

`MODIFY` 只改类型，`CHANGE` 能改名字但必须把类型再写一遍 —— 这是个很容易忘的细节。

**删除三兄弟的区别，这是高频面试题也是高频事故：**

| 语句 | 删什么 | 能回滚吗 | 自增值 | 速度 |
|---|---|---|---|---|
| `DELETE FROM users;` | 一行行删数据，表还在 | **能**（DML，走事务） | 保留，继续往后递增 | 慢 |
| `TRUNCATE TABLE users;` | 清空数据，表结构还在 | **不能**（DDL，隐式提交） | **重置为 1** | 快 |
| `DROP TABLE users;` | 表和数据一起没了 | **不能** | — | 快 |

实操上的两条规矩：

1. **`DELETE` 不加 `WHERE` 等于 `TRUNCATE` 但更慢**，而且很可能不是你想要的。手敲 `DELETE` 时先写 `WHERE` 再写前面部分。
2. 线上执行删改前，先把同样的 `WHERE` 用 `SELECT COUNT(*)` 跑一遍，确认命中行数符合预期。

---

## 4. 数据类型怎么选

选错类型的代价是后期迁移，而迁移一张大表很可能要停服。开头就选对。

### 4.1 整数

| 类型 | 字节 | 有符号范围 | 用在哪 |
|---|---|---|---|
| `TINYINT` | 1 | -128 ~ 127 | 状态位、枚举、布尔 |
| `SMALLINT` | 2 | ±3.2 万 | 年龄、数量 |
| `INT` | 4 | ±21 亿 | 绝大多数计数 |
| `BIGINT` | 8 | ±9.2×10¹⁸ | **主键**、金额分、时间戳 |

**主键用 `BIGINT` 不要用 `INT`**。`INT` 上限 21 亿，看着够用，但订单、日志这类表几年就能撞线，而主键类型变更是大手术。多 4 个字节换一个永不翻车，便宜。

`INT(11)` 里的 11 **不是长度限制**，只是显示宽度提示，对存储范围毫无影响 —— MySQL 8.0.17 起已经废弃这个写法。所以写 `INT` 就行，别写 `INT(11)`。

### 4.2 小数：钱绝对不能用 DOUBLE

| 类型 | 精确吗 | 用在哪 |
|---|---|---|
| `FLOAT` / `DOUBLE` | **不精确**（二进制浮点） | 经纬度、权重、评分 |
| `DECIMAL(M,D)` | **精确**（定点） | **金额**、汇率、库存 |

为什么钱不能用浮点：

```sql
CREATE TABLE t (d DOUBLE, dec1 DECIMAL(10,2));
INSERT INTO t VALUES (0.1 + 0.2, 0.1 + 0.2);
SELECT d = 0.3, dec1 = 0.3 FROM t;
```

```
-- 示意输出
+-----------+--------------+
| d = 0.3   | dec1 = 0.3   |
+-----------+--------------+
|         0 |            1 |
+-----------+--------------+
```

`DOUBLE` 存的 `0.1+0.2` 其实是 `0.30000000000000004`，和 `0.3` 不相等。账目上差一分钱就是对不上账。

`DECIMAL(12,2)` 的意思是**总共 12 位数字，其中 2 位是小数** —— 整数部分 10 位，最大约 100 亿，够绝大多数业务。Java 侧对应 `BigDecimal`，不要用 `double` 接（第 15 节细说）。

> 另一种做法是**用 `BIGINT` 存「分」**，比如 199.00 元存成 19900。好处是整数运算绝对不出错，坏处是每次展示都要除 100、容易漏。新项目建议直接 `DECIMAL`。

### 4.3 字符串

| 类型 | 长度 | 特点 | 用在哪 |
|---|---|---|---|
| `CHAR(n)` | 固定 n 个字符 | 不足补空格，取出时去掉 | 定长码：手机号加密串、MD5、国家代码 |
| `VARCHAR(n)` | 变长，最多 n 个字符 | 多存 1–2 字节记长度 | **绝大多数文本字段** |
| `TEXT` | 最多 64 KB | **不能有默认值**，长字段影响性能 | 文章正文、备注 |
| `LONGTEXT` | 最多 4 GB | 同上 | 几乎不该用 |
| `JSON` | — | MySQL 5.7+，可用 `->>` 取值 | 结构不固定的扩展属性 |

三条经验：

1. **`VARCHAR(n)` 的 n 是字符数不是字节数**（MySQL 5.0 以后）。`VARCHAR(50)` 能存 50 个汉字。
2. **n 别乱给大**。虽然 `VARCHAR(255)` 和 `VARCHAR(50)` 实际占用一样（按内容长度），但 MySQL 排序、建临时表时会**按声明的最大长度**算内存，字段开太大会让排序退化到磁盘。按业务上限给。
3. **能不用 `TEXT` 就不用**。要存长文本，考虑拆一张附属表，主表只留 id —— 这样 `SELECT *` 不会把几十 KB 的正文一起捞出来。

### 4.4 时间：DATETIME 还是 TIMESTAMP

这是数据类型里最容易选错的一个。

| | `DATETIME` | `TIMESTAMP` |
|---|---|---|
| 字节 | 5（+小数秒） | 4（+小数秒） |
| 范围 | 1000-01-01 ~ 9999-12-31 | **1970-01-01 ~ 2038-01-19** |
| 存的是 | **字面值**，原样存取 | **UTC 时间戳**，写入时按会话时区转 UTC，读出时转回来 |
| 改时区后 | 显示值不变 | **显示值跟着变** |

怎么选：

- **业务时间（创建时间、支付时间、预约时间）用 `DATETIME`。** 它存字面值，不会因为服务器时区配置变动而整体平移，排查问题时你看到的就是当时写进去的那个值。
- **需要自动跟随时区的场景用 `TIMESTAMP`**，但记住它 **2038 年就溢出了**，而且范围里没有 1970 年之前，存生日会直接报错。

另外两个：

- `DATE`：只有年月日，存生日、账期。
- `TIME`：只有时分秒，存营业时间段。

**不要用 `INT` 存时间戳**。省了 1 个字节，代价是所有 SQL 里都没法直接看懂、没法用 `DATE_FORMAT`、没法按月分组，不值。

### 4.5 布尔

MySQL **没有真正的布尔类型**。`BOOLEAN` / `BOOL` 只是 `TINYINT(1)` 的别名，`TRUE` = 1，`FALSE` = 0。

```sql
CREATE TABLE t (flag BOOLEAN);
INSERT INTO t VALUES (TRUE);
SELECT flag FROM t;        -- 查出来是 1，不是 true
```

Java 侧 `rs.getBoolean("flag")` 会帮你把 0/1 翻译成 `boolean`，所以用起来没障碍。但要注意：**`TINYINT` 能存 2、3、-1**，数据库层面挡不住，真要做开关字段，靠代码保证只写 0/1，或者干脆用 `status TINYINT` 表示多状态。

### 4.6 选型速查

| 业务字段 | 推荐类型 |
|---|---|
| 主键 | `BIGINT AUTO_INCREMENT` |
| 用户名、标题、地址 | `VARCHAR(n)`，n 按业务上限 |
| 金额 | `DECIMAL(12,2)` |
| 数量、计数 | `INT` |
| 状态、类型、开关 | `TINYINT` + 代码里定常量 |
| 业务时间 | `DATETIME` |
| 生日、账期 | `DATE` |
| MD5、UUID、定长编码 | `CHAR(32)` / `CHAR(36)` |
| 文章正文 | `TEXT`（或拆表） |
| 不固定扩展属性 | `JSON` |

---

## 5. 约束：把规则交给数据库

约束的价值在于**它是最后一道防线**。应用层校验可以被绕过（多个服务写同一张表、有人手动跑 SQL、脚本批量导入），数据库约束绕不过去。

### 5.1 五种约束

```sql
CREATE TABLE demo_constraint (
  id       BIGINT       NOT NULL AUTO_INCREMENT,       -- ① 主键 + 自增
  username VARCHAR(50)  NOT NULL,                       -- ② 非空
  email    VARCHAR(100)     NULL,
  age      INT              NULL,
  status   TINYINT      NOT NULL DEFAULT 1,             -- ③ 默认值
  PRIMARY KEY (id),
  UNIQUE KEY uk_username (username),                    -- ④ 唯一
  CONSTRAINT ck_age CHECK (age IS NULL OR age BETWEEN 0 AND 150)  -- ⑤ 检查
);
```

| 约束 | 作用 | 违反时 |
|---|---|---|
| `PRIMARY KEY` | 唯一标识一行，非空且唯一 | `Duplicate entry` |
| `NOT NULL` | 必填 | `Column 'x' cannot be null` |
| `UNIQUE` | 不允许重复值 | `Duplicate entry 'alice' for key 'uk_username'` |
| `DEFAULT` | 不传时用默认值 | — |
| `CHECK` | 值必须满足条件（**MySQL 8.0.16 才真正生效**） | `Check constraint 'ck_age' is violated` |

> `CHECK` 在 MySQL 8.0.16 之前是「语法接受但完全忽略」，所以老项目里的 `CHECK` 可能从来没起过作用。

### 5.2 AUTO_INCREMENT 的几个细节

```sql
INSERT INTO users (username, password) VALUES ('alice', 'x');
SELECT LAST_INSERT_ID();     -- 拿刚插入的自增 id
```

- **自增值不会因为 `DELETE` 回退。** 删掉 id=5，下一条还是 6。想重置要 `ALTER TABLE users AUTO_INCREMENT = 1`（或 `TRUNCATE`）。
- **自增值在 MySQL 8.0 之前重启会回退**（它只存在内存里，重启后按 `MAX(id)+1` 重算）。8.0 起写进 redo log，重启不再回退。
- **插入失败也会消耗自增值。** 唯一键冲突失败一次，id 就跳过一个号。所以**自增主键不保证连续**，业务上需要连续编号的（比如发票号）必须单独做，不能依赖主键。

### 5.3 外键：为什么大厂常常不建

```sql
ALTER TABLE orders
  ADD CONSTRAINT fk_orders_user
  FOREIGN KEY (user_id) REFERENCES users(id)
  ON DELETE RESTRICT        -- 用户还有订单时，禁止删用户
  ON UPDATE CASCADE;        -- 用户 id 变了，订单跟着变
```

`ON DELETE` 的四个选项：

| 选项 | 行为 |
|---|---|
| `RESTRICT` / `NO ACTION` | 有子记录就不许删（默认） |
| `CASCADE` | 删父记录时连带删子记录 —— **危险，一条 DELETE 能连锁删掉一片** |
| `SET NULL` | 子记录的外键列置 NULL（列必须允许 NULL） |

外键在数据正确性上是好东西，但互联网项目里常常**故意不建**，原因是：

1. **写入性能**：每次插入订单都要去 `users` 表校验一次，并且会加锁，高并发下成为瓶颈。
2. **分库分表后失效**：`users` 和 `orders` 不在同一个库，外键根本建不了。
3. **影响运维**：导数据、改表结构时必须按依赖顺序操作，批量导入前得先 `SET FOREIGN_KEY_CHECKS=0`。
4. **级联删除的事故**：`CASCADE` 配上一条写错的 `DELETE`，可以让几张表一起清空。

折中做法：**建索引但不建外键约束** —— 即 `KEY idx_user_id (user_id)`，关联查询的性能照样有，一致性交给应用层的事务来保证。本文的 `orders` 表就是这么做的。

---

## 6. DML：增、改、删

本节起用的测试数据在 [`demo/jdbc/sql/seed.sql`](demo/jdbc/sql/seed.sql)，7 个用户、9 笔订单：

```
-- users（示意）
+----+----------+----------+------+---------+------+--------+---------------------+
| id | username | nickname | age  | balance | city | status | created_at          |
+----+----------+----------+------+---------+------+--------+---------------------+
|  1 | alice    | 爱丽丝   |   28 | 1000.00 | 北京 |      1 | 2026-11-01 09:00:00 |
|  2 | bob      | 鲍勃     |   35 |  250.50 | 上海 |      1 | 2026-11-02 10:30:00 |
|  3 | carol    | 卡罗尔   | NULL |    0.00 | 北京 |      1 | 2026-11-03 14:20:00 |
|  4 | dave     | 戴夫     |   42 | 5000.00 | 深圳 |      0 | 2026-11-05 08:15:00 |
|  5 | erin     | 艾琳     |   28 |  320.00 | 上海 |      1 | 2026-11-08 19:45:00 |
|  6 | frank    | 弗兰克   |   31 |   80.00 | 北京 |      1 | 2026-11-12 11:05:00 |
|  7 | grace    | 格蕾丝   |   25 |   10.00 | 杭州 |      1 | 2026-11-15 16:00:00 |
+----+----------+----------+------+---------+------+--------+---------------------+

-- orders（示意）
+----+---------------+---------+---------+-----------+---------------------+
| id | order_no      | user_id | amount  | status    | paid_at             |
+----+---------------+---------+---------+-----------+---------------------+
|  1 | NO20261101001 |       1 |  199.00 | PAID      | 2026-11-01 09:30:00 |
|  2 | NO20261101002 |       1 |   59.90 | PAID      | 2026-11-01 10:00:00 |
|  3 | NO20261102001 |       2 | 1299.00 | PAID      | 2026-11-02 11:00:00 |
|  4 | NO20261103001 |       3 |   88.00 | CREATED   | NULL                |
|  5 | NO20261105001 |       4 | 2599.00 | CANCELLED | NULL                |
|  6 | NO20261108001 |       5 |   45.50 | PAID      | 2026-11-08 20:00:00 |
|  7 | NO20261108002 |       5 |  320.00 | CREATED   | NULL                |
|  8 | NO20261112001 |       6 |   76.00 | PAID      | 2026-11-12 11:30:00 |
|  9 | NO20261112002 |       1 |  450.00 | CREATED   | NULL                |
+----+---------------+---------+---------+-----------+---------------------+
```

注意 `grace`（id=7）**没有任何订单** —— 第 9 节讲 `LEFT JOIN` 时要用到她。

### 6.1 INSERT

```sql
-- 单行：显式列出列名（强烈建议，表加字段后这条 SQL 不会坏）
INSERT INTO users (username, password, nickname, age, balance, city)
VALUES ('alice', 'hash_x', '爱丽丝', 28, 1000.00, '北京');

-- 多行：一条语句插 3 行，比 3 条单独的 INSERT 快得多
INSERT INTO users (username, password, nickname, age, city) VALUES
  ('bob',   'hash_y', '鲍勃',   35, '上海'),
  ('carol', 'hash_z', '卡罗尔', NULL, '北京'),
  ('dave',  'hash_w', '戴夫',   42, '深圳');

-- 省略列名：必须按表结构顺序给全部列，加字段就报错。别用。
INSERT INTO users VALUES (...);   -- ✗
```

没传的列按 `DEFAULT` 填，没有默认值又 `NOT NULL` 的列会报错。

### 6.2 INSERT ... ON DUPLICATE KEY UPDATE

「有就更新，没有就插入」，业务上叫 upsert。靠**唯一键冲突**触发：

```sql
INSERT INTO users (username, password, nickname, city)
VALUES ('alice', 'hash_new', '爱丽丝2', '广州')
ON DUPLICATE KEY UPDATE
  nickname = VALUES(nickname),      -- VALUES(x) 指「本次想插入的 x 值」
  city     = VALUES(city),
  updated_at = CURRENT_TIMESTAMP;
```

```
-- 示意输出
Query OK, 2 rows affected
```

**影响行数 2 不是改了 2 行**，这是个经典困惑：`ON DUPLICATE KEY UPDATE` 的返回值约定是 —— 插入新行返回 1，更新已有行返回 **2**，值完全没变返回 0。Java 里拿 `executeUpdate()` 的返回值判断「插入还是更新」要知道这个规则。

> MySQL 8.0.20 起 `VALUES(col)` 被标记为废弃，新写法是给插入行起别名：
> ```sql
> INSERT INTO users (username, nickname) VALUES ('alice', '爱丽丝2') AS new
> ON DUPLICATE KEY UPDATE nickname = new.nickname;
> ```

### 6.3 REPLACE INTO 的坑

```sql
REPLACE INTO users (username, password) VALUES ('alice', 'hash_new');
```

看着像 upsert，实际是 **`DELETE` + `INSERT`**。后果：

1. **其他字段全部丢失回默认值** —— 上面这条执行完，alice 的 `nickname`、`age`、`balance`、`city` 全没了。
2. **主键会变**，因为是新插入的行，`id` 变成新的自增值。于是所有引用旧 id 的数据全部悬空。
3. 触发 `ON DELETE CASCADE`，连带删掉子表数据。

**结论：想做 upsert 一律用 `ON DUPLICATE KEY UPDATE`，不要用 `REPLACE INTO`。**

### 6.4 UPDATE

```sql
UPDATE users SET balance = 2000.00 WHERE id = 1;              -- 单字段
UPDATE users SET nickname = '新名字', city = '广州' WHERE id = 1; -- 多字段，逗号分隔不是 AND
UPDATE users SET balance = balance + 100 WHERE id = 1;         -- 基于原值计算（原子的）
UPDATE users SET status = 0 WHERE city = '北京' AND age > 30;   -- 批量
```

```
-- 示意输出
Query OK, 1 row affected
Rows matched: 1  Changed: 1  Warnings: 0
```

注意 `Rows matched` 和 `Changed` 的区别：如果新值和旧值一样，`matched` 是 1 但 `Changed` 是 0，而 **JDBC 的 `executeUpdate()` 默认返回的是 `Changed`**。所以「更新成功但返回 0」是正常现象，不代表 `WHERE` 没命中。第 14 节会讲怎么用 `useAffectedRows=true` 改变这个行为。

**两条安全规矩：**

1. **`UPDATE` 不带 `WHERE` 会更新全表。** 这是最经典的生产事故。MySQL 客户端可以加 `--safe-updates`（或 `SET sql_safe_updates=1`）强制要求 `WHERE` 里带主键或 `LIMIT`。
2. **扣减类更新要在 SQL 里判断，不要先查再写。**

```sql
-- ✗ 查出来是 100，减 50 后写回 50 —— 并发下两个请求都查到 100，最后只扣了一次
SELECT balance FROM users WHERE id = 1;    -- 100
UPDATE users SET balance = 50 WHERE id = 1;

-- ✓ 条件写进 SQL，靠影响行数判断成功与否，并发安全
UPDATE users SET balance = balance - 50 WHERE id = 1 AND balance >= 50;
-- 返回 1 = 扣成功；返回 0 = 余额不足，没扣
```

这个模式（把判断放进 `WHERE`，用影响行数当返回值）在库存扣减、状态流转上都通用，是避免超卖的基本功。

### 6.5 DELETE

```sql
DELETE FROM users WHERE id = 7;
DELETE FROM orders WHERE status = 'CANCELLED' AND created_at < '2026-01-01';
DELETE FROM orders WHERE status = 'CANCELLED' ORDER BY id LIMIT 1000;   -- 分批删
```

大表删数据一定要 `LIMIT` 分批。一次 `DELETE` 掉 500 万行会产生巨大的 undo log、长时间持有行锁、把主从延迟拉到几分钟。写个循环每次删 1000 行、中间 `sleep` 一下，总耗时长一点但不影响线上。

**软删除**在业务系统里更常见 —— 加一个 `deleted` 字段，删除变成 `UPDATE`：

```sql
UPDATE users SET deleted = 1 WHERE id = 7;
SELECT * FROM users WHERE deleted = 0;   -- 所有查询都要带这个条件，这是代价
```

---

## 7. DQL：查询是重头戏

`SELECT` 占实际工作量的 80%。完整语法顺序：

```sql
SELECT   字段列表
FROM     表
WHERE    行过滤
GROUP BY 分组
HAVING   组过滤
ORDER BY 排序
LIMIT    分页;
```

**但执行顺序和书写顺序不一样**，理解这个能解释很多报错：

```
FROM → WHERE → GROUP BY → HAVING → SELECT → ORDER BY → LIMIT
```

因为 `SELECT` 在 `WHERE` 之后执行，所以 **`WHERE` 里不能用 `SELECT` 定义的别名**；而 `ORDER BY` 在 `SELECT` 之后，所以 `ORDER BY` **可以**用别名。

```sql
SELECT username, age + 1 AS next_age FROM users WHERE next_age > 30;  -- ✗ Unknown column 'next_age'
SELECT username, age + 1 AS next_age FROM users ORDER BY next_age;    -- ✓
```

### 7.1 SELECT 字段

```sql
SELECT * FROM users;                              -- 开发期方便，线上别用
SELECT id, username, balance FROM users;          -- 只取需要的列
SELECT username AS name, balance AS money FROM users;
SELECT DISTINCT city FROM users;                  -- 去重
SELECT COUNT(*) FROM users;
SELECT 1;                                         -- 不查表，常用来做连接健康检查
```

**为什么线上不该 `SELECT *`：**

1. 把 `TEXT`、`BLOB` 这些大字段也捞出来，网络和内存白白浪费。
2. **破坏覆盖索引** —— 本来查 `(city, age)` 可以只读索引不回表，`SELECT *` 强制回表读整行。
3. 表加字段后，依赖列顺序的代码（`rs.getString(3)`）会悄悄错位。

### 7.2 WHERE 条件

```sql
-- 比较
WHERE age > 30
WHERE age >= 28 AND age <= 35
WHERE age BETWEEN 28 AND 35          -- 等价于上一行，含两端
WHERE city != '北京'                  -- <> 也可以
WHERE status = 1 AND city = '上海'
WHERE city = '北京' OR city = '上海'
WHERE city IN ('北京', '上海')         -- 等价于上一行，更清晰

-- 模糊
WHERE username LIKE 'a%'             -- 以 a 开头，能用索引
WHERE username LIKE '%ce'            -- 以 ce 结尾，索引失效
WHERE username LIKE '%ali%'          -- 包含，索引失效
WHERE username LIKE 'a_i%'           -- _ 匹配单个字符

-- 空值
WHERE age IS NULL
WHERE age IS NOT NULL
```

**`NULL` 是全 SQL 最大的坑，单独说。**

`NULL` 的含义是「未知」，不是「空」也不是「0」。任何和 `NULL` 的比较结果都是 `NULL`（既不是真也不是假）：

```sql
SELECT age = NULL, age != NULL, NULL = NULL, 1 + NULL, CONCAT('x', NULL)
FROM users WHERE id = 3;
```

```
-- 示意输出（carol 的 age 是 NULL）
+-----------+------------+-----------+----------+------------------+
| age = NULL| age != NULL| NULL = NULL| 1 + NULL| CONCAT('x', NULL)|
+-----------+------------+-----------+----------+------------------+
|      NULL |       NULL |      NULL |    NULL  | NULL             |
+-----------+------------+-----------+----------+------------------+
```

所以：

```sql
WHERE age = NULL        -- ✗ 永远查不到任何行
WHERE age IS NULL       -- ✓
```

更阴险的是**取反时会漏行**：

```sql
SELECT
  (SELECT COUNT(*) FROM users)                   AS 总数,
  (SELECT COUNT(*) FROM users WHERE age > 30)    AS 大于30,
  (SELECT COUNT(*) FROM users WHERE age <= 30)   AS 小于等于30;
```

```
-- 示意输出
+--------+----------+--------------+
| 总数   | 大于30   | 小于等于30   |
+--------+----------+--------------+
|      7 |        3 |            3 |
+--------+----------+--------------+
```

`age > 30` 命中 bob 35、frank 31、dave 42；`age <= 30` 命中 alice 28、erin 28、grace 25。**3 + 3 = 6，比总数少 1** —— 两个互补条件加起来不等于总数，漏掉的那一行是 `age IS NULL` 的 carol，她两边都不算。

报表对不上数字，一大半是这个原因。想把 NULL 算进来：

```sql
WHERE age <= 30 OR age IS NULL
WHERE IFNULL(age, 0) <= 30          -- 或者用 IFNULL 给默认值（但会导致索引失效）
WHERE COALESCE(age, 0) <= 30        -- COALESCE 是标准 SQL 写法，支持多个候选
```

### 7.3 ORDER BY

```sql
SELECT username, balance FROM users ORDER BY balance DESC;             -- 降序
SELECT username, city, age FROM users ORDER BY city ASC, age DESC;     -- 多字段
SELECT username, age FROM users ORDER BY age DESC;                     -- NULL 排哪？
```

```
-- 示意输出：MySQL 里 NULL 被当作最小值
+----------+------+
| username | age  |
+----------+------+
| dave     |   42 |
| bob      |   35 |
| frank    |   31 |
| alice    |   28 |
| erin     |   28 |
| grace    |   25 |
| carol    | NULL |     ← DESC 时 NULL 在最后
+----------+------+
```

`ASC` 时 `NULL` 在最前。想控制 NULL 位置，MySQL 没有 `NULLS LAST` 语法，用这个技巧：

```sql
ORDER BY age IS NULL, age ASC;    -- 布尔值 0/1 参与排序，NULL 强制排最后
```

**`age = 28` 的 alice 和 erin 谁在前？不确定。** 排序字段有并列值时，MySQL 不保证相同值之间的顺序（不是稳定排序）。分页场景下这会导致**同一条记录在第 1 页和第 2 页都出现，或者两页都不出现**。解决办法：**排序字段里永远追加一个唯一列兜底**。

```sql
ORDER BY age DESC, id DESC;    -- ✓ 结果完全确定
```

### 7.4 LIMIT 与分页

```sql
SELECT * FROM users LIMIT 3;             -- 前 3 条
SELECT * FROM users LIMIT 2, 3;          -- 跳过 2 条，取 3 条
SELECT * FROM users LIMIT 3 OFFSET 2;    -- 同上，可读性更好
```

分页公式：第 `page` 页、每页 `size` 条 → `LIMIT size OFFSET (page-1)*size`。

**深分页问题**：

```sql
SELECT * FROM orders ORDER BY id LIMIT 20 OFFSET 1000000;
```

这条 SQL 会**真的读出 1000020 行，然后丢掉前 100 万行**，只为返回 20 行。越往后翻越慢。

两种解法：

```sql
-- 解法一：游标分页（记住上一页最后一个 id）。最快，但没法跳页
SELECT * FROM orders WHERE id > 1000000 ORDER BY id LIMIT 20;

-- 解法二：延迟关联（先用覆盖索引拿 20 个 id，再回表取整行）
SELECT o.* FROM orders o
JOIN (SELECT id FROM orders ORDER BY id LIMIT 20 OFFSET 1000000) t
  ON o.id = t.id;
```

**另外：`LIMIT` 不加 `ORDER BY` 的结果是不确定的。** 没有排序时 MySQL 按它方便的顺序返回，换个执行计划结果就变了。分页查询必须有确定的 `ORDER BY`。

---

## 8. 聚合与分组

### 8.1 五个聚合函数

```sql
SELECT
  COUNT(*)      AS 总人数,
  COUNT(age)    AS 填了年龄的人数,
  SUM(balance)  AS 总余额,
  AVG(age)      AS 平均年龄,
  MAX(balance)  AS 最高余额,
  MIN(balance)  AS 最低余额
FROM users;
```

```
-- 示意输出
+----------+------------------+-----------+------------+------------+-----------+
| 总人数   | 填了年龄的人数   | 总余额    | 平均年龄   | 最高余额   | 最低余额  |
+----------+------------------+-----------+------------+------------+-----------+
|        7 |                6 |   6660.50 |    31.5000 |    5000.00 |      0.00 |
+----------+------------------+-----------+------------+------------+-----------+
```

**`COUNT(*)` 和 `COUNT(列)` 不一样**，这是最高频的面试题：

| 写法 | 数什么 |
|---|---|
| `COUNT(*)` | 行数，**包括所有列都是 NULL 的行** |
| `COUNT(age)` | `age` 不为 NULL 的行数 |
| `COUNT(1)` | 和 `COUNT(*)` 完全等价，性能也一样（InnoDB 里优化器会选最小的索引） |
| `COUNT(DISTINCT city)` | 去重后的城市数 |

上面 7 和 6 的差别就是 carol 的 `age IS NULL`。

**同理 `AVG` 也忽略 NULL**：`AVG(age)` 是 `(28+35+42+28+31+25)/6 = 31.5`，分母是 6 不是 7。如果你想按 7 个人算（把 NULL 当 0），要写 `AVG(IFNULL(age,0))` 或 `SUM(age)/COUNT(*)`。这个差别在做报表时会导致数字对不上。

### 8.2 GROUP BY

```sql
SELECT city, COUNT(*) AS 人数, AVG(age) AS 平均年龄, SUM(balance) AS 总余额
FROM users
GROUP BY city
ORDER BY 人数 DESC;
```

```
-- 示意输出
+------+--------+------------+----------+
| city | 人数   | 平均年龄   | 总余额   |
+------+--------+------------+----------+
| 北京 |      3 |    29.5000 |  1080.00 |
| 上海 |      2 |    31.5000 |   570.50 |
| 深圳 |      1 |    42.0000 |  5000.00 |
| 杭州 |      1 |    25.0000 |    10.00 |
+------+--------+------------+----------+
```

北京 3 人（alice 28、carol NULL、frank 31），平均年龄 `(28+31)/2 = 29.5` —— 又一次体现 `AVG` 忽略 NULL。

**`GROUP BY` 的铁律：`SELECT` 里只能出现「分组字段」和「聚合函数」。**

```sql
SELECT city, username, COUNT(*) FROM users GROUP BY city;   -- ✗
```

```
-- 示意输出
ERROR 1055 (42000): Expression #2 of SELECT list is not in GROUP BY clause and
contains nonaggregated column 'java_basics.users.username' which is not
functionally dependent on columns in GROUP BY clause; this is incompatible with
sql_mode=only_full_group_by
```

因为「北京」这组有 3 个 username，MySQL 不知道该返回哪一个。MySQL 5.7+ 默认开启 `only_full_group_by` 会直接报错；**老项目把这个模式关掉后它会随机返回一个值**，这是数据不一致的常见来源。遇到这个报错不要去关 `sql_mode`，而是想清楚你到底要哪一行（通常需要窗口函数或子查询）。

如果确实只是想取组内任意一个值，用聚合函数明确表达意图：

```sql
SELECT city, MAX(username) AS 某个用户, COUNT(*) FROM users GROUP BY city;  -- ✓
```

### 8.3 HAVING vs WHERE

两个都是过滤，区别在**时机**：

| | `WHERE` | `HAVING` |
|---|---|---|
| 时机 | 分组**前**，过滤行 | 分组**后**，过滤组 |
| 能用聚合函数吗 | **不能** | **能** |
| 能用 SELECT 别名吗 | 不能 | 能 |

```sql
-- 只统计启用状态的用户，找出人数 >= 2 的城市
SELECT city, COUNT(*) AS 人数
FROM users
WHERE status = 1            -- 先把 dave（status=0）排除掉
GROUP BY city
HAVING 人数 >= 2            -- 再筛掉人数不够的组
ORDER BY 人数 DESC;
```

```
-- 示意输出
+------+--------+
| city | 人数   |
+------+--------+
| 北京 |      3 |
| 上海 |      2 |
+------+--------+
```

逐步跟一遍这条 SQL：`WHERE status = 1` 先把 dave 排除，于是深圳这一组整个消失；分组后得到北京 3（alice、carol、frank）、上海 2（bob、erin）、杭州 1（grace）；`HAVING 人数 >= 2` 再把杭州筛掉。**注意 `HAVING` 用了 `SELECT` 里的别名 `人数`，这是合法的；换成 `WHERE 人数 >= 2` 就会报 `Unknown column`。**

**性能上 `WHERE` 永远优于 `HAVING`**，因为它在分组前就把行过滤掉了，分组要处理的数据更少。能用 `WHERE` 写的条件不要放到 `HAVING` 里。

### 8.4 GROUP_CONCAT：把组内的值拼起来

```sql
SELECT city, GROUP_CONCAT(username ORDER BY id SEPARATOR ', ') AS 用户列表
FROM users GROUP BY city;
```

```
-- 示意输出
+------+---------------------+
| city | 用户列表            |
+------+---------------------+
| 上海 | bob, erin           |
| 北京 | alice, carol, frank |
| 杭州 | grace               |
| 深圳 | dave                |
+------+---------------------+
```

注意 `GROUP_CONCAT` 的结果**有长度上限**，默认 `group_concat_max_len = 1024` 字节，超了会**静默截断**（不报错）。做数据导出时很容易踩到。

---

## 9. 多表查询：JOIN 与子查询

### 9.1 三种 JOIN

用一张图说清楚：

```
users（7 行）                orders（9 行）
 id=1 alice  ─────┬──────→  id=1,2,9  (3 笔)
 id=2 bob    ─────┼──────→  id=3      (1 笔)
 id=3 carol  ─────┼──────→  id=4      (1 笔)
 id=4 dave   ─────┼──────→  id=5      (1 笔)
 id=5 erin   ─────┼──────→  id=6,7    (2 笔)
 id=6 frank  ─────┴──────→  id=8      (1 笔)
 id=7 grace        ✗        （没有订单）
```

| JOIN | 保留谁 | 结果行数 |
|---|---|---|
| `INNER JOIN` | 只保留两边都匹配的 | 9（grace 被丢掉） |
| `LEFT JOIN` | 保留左表全部，右表没有就填 NULL | 10（9 + grace 一行） |
| `RIGHT JOIN` | 保留右表全部 | 9（每笔订单都有用户） |

```sql
-- INNER JOIN：有订单的用户及其订单
SELECT u.username, o.order_no, o.amount, o.status
FROM users u
INNER JOIN orders o ON u.id = o.user_id
ORDER BY u.id, o.id;
```

```
-- 示意输出（9 行，没有 grace）
+----------+---------------+---------+-----------+
| username | order_no      | amount  | status    |
+----------+---------------+---------+-----------+
| alice    | NO20261101001 |  199.00 | PAID      |
| alice    | NO20261101002 |   59.90 | PAID      |
| alice    | NO20261112002 |  450.00 | CREATED   |
| bob      | NO20261102001 | 1299.00 | PAID      |
| carol    | NO20261103001 |   88.00 | CREATED   |
| dave     | NO20261105001 | 2599.00 | CANCELLED |
| erin     | NO20261108001 |   45.50 | PAID      |
| erin     | NO20261108002 |  320.00 | CREATED   |
| frank    | NO20261112001 |   76.00 | PAID      |
+----------+---------------+---------+-----------+
```

```sql
-- LEFT JOIN：所有用户 + 订单统计（包括一笔订单都没有的）
SELECT u.username,
       COUNT(o.id)            AS 订单数,
       IFNULL(SUM(o.amount),0) AS 总金额
FROM users u
LEFT JOIN orders o ON u.id = o.user_id
GROUP BY u.id, u.username
ORDER BY 订单数 DESC, u.id;
```

```
-- 示意输出（7 行，grace 在最后，订单数 0）
+----------+---------+----------+
| username | 订单数  | 总金额   |
+----------+---------+----------+
| alice    |       3 |   708.90 |
| erin     |       2 |   365.50 |
| bob      |       1 |  1299.00 |
| carol    |       1 |    88.00 |
| dave     |       1 |  2599.00 |
| frank    |       1 |    76.00 |
| grace    |       0 |     0.00 |
+----------+---------+----------+
```

这里有两个关键细节：

1. **用 `COUNT(o.id)` 不要用 `COUNT(*)`。** `LEFT JOIN` 后 grace 那一行的 `o.id` 是 NULL，`COUNT(o.id)` 得 0（正确），而 `COUNT(*)` 数的是行数，会得 1（错误）。
2. **`SUM` 遇到全 NULL 返回 NULL 不是 0**，所以要 `IFNULL(SUM(...), 0)` 包一层。

**`LEFT JOIN` 最大的坑：条件写在 `ON` 里还是 `WHERE` 里，结果完全不同。**

```sql
-- 写在 WHERE：grace 的那行 o.status 是 NULL，被 WHERE 过滤掉 → LEFT JOIN 退化成 INNER JOIN
SELECT u.username, o.order_no FROM users u
LEFT JOIN orders o ON u.id = o.user_id
WHERE o.status = 'PAID';
-- 结果 5 行，只有已支付订单的用户

-- 写在 ON：先按条件匹配，再保留左表全部 → grace 和其他没有 PAID 订单的用户都在
SELECT u.username, o.order_no FROM users u
LEFT JOIN orders o ON u.id = o.user_id AND o.status = 'PAID';
-- 结果 8 行：5 笔 PAID + carol/dave/grace 各一行 NULL
```

记法：**`ON` 决定怎么配对，`WHERE` 决定最终留哪些行**。要「所有用户，附带他们的已支付订单」就写 `ON`；要「只看有已支付订单的用户」就写 `WHERE`。

### 9.2 子查询

```sql
-- 标量子查询：返回单个值
SELECT username, balance FROM users
WHERE balance > (SELECT AVG(balance) FROM users);

-- IN 子查询：返回一列
SELECT username FROM users
WHERE id IN (SELECT user_id FROM orders WHERE status = 'PAID');

-- EXISTS：只判断存不存在，不关心内容
SELECT username FROM users u
WHERE EXISTS (SELECT 1 FROM orders o WHERE o.user_id = u.id AND o.status = 'PAID');

-- NOT EXISTS：找出没有已支付订单的用户
SELECT username FROM users u
WHERE NOT EXISTS (SELECT 1 FROM orders o WHERE o.user_id = u.id AND o.status = 'PAID');

-- 派生表：子查询当表用（必须起别名）
SELECT city, AVG(order_cnt) FROM (
  SELECT u.city, COUNT(o.id) AS order_cnt
  FROM users u LEFT JOIN orders o ON u.id = o.user_id
  GROUP BY u.id, u.city
) t GROUP BY city;
```

**`NOT IN` 碰上 NULL 会返回空结果**，这是个很隐蔽的坑：

```sql
-- 如果子查询结果里有一个 NULL，整个 NOT IN 永远为假，一行都查不到
SELECT username FROM users WHERE id NOT IN (SELECT user_id FROM orders);
```

因为 `id NOT IN (1,2,NULL)` 展开是 `id!=1 AND id!=2 AND id!=NULL`，最后一项永远是 `NULL`（未知），整个 `AND` 结果就不可能为真。**所以 `NOT IN` 的子查询一定要加 `WHERE xxx IS NOT NULL`，或者直接改用 `NOT EXISTS`**（`NOT EXISTS` 没有这个问题）。

### 9.3 UNION

```sql
SELECT username, 'VIP' AS 类型 FROM users WHERE balance >= 1000
UNION
SELECT username, '普通' AS 类型 FROM users WHERE balance < 1000;
```

| | 去重 | 排序 | 性能 |
|---|---|---|---|
| `UNION` | **会**去重 | 为了去重可能带排序 | 慢 |
| `UNION ALL` | 不去重 | 不排序 | **快** |

**确定不会有重复时一律用 `UNION ALL`。** `UNION` 的去重要建临时表做唯一性比较，数据量大时开销明显。

两条限制：各个 `SELECT` 的**列数必须相同、类型要兼容**；`ORDER BY` 只能写在最后一个 `SELECT` 后面，作用于合并后的整体结果。

### 9.4 JOIN 的性能要点

**JOIN 的关联字段必须有索引。** 没索引的 JOIN 是 `O(n×m)` 的嵌套循环，两张 10 万行的表能跑到几分钟。`orders.user_id` 上有 `idx_user_created`（第一列是 `user_id`），所以上面的 JOIN 能走索引。

**关联表数量控制在 3 张以内。** 超过 3 张 JOIN，优化器选错执行计划的概率大增，而且很难维护。真需要多表数据时，拆成几次简单查询在应用层拼装，往往比一条巨型 SQL 更快也更好调。

**小表驱动大表。** `INNER JOIN` 时优化器会自己选，但 `LEFT JOIN` 固定以左表为驱动表，所以左边放小表。

---

## 10. 索引与事务

这一节是 MySQL 部分的核心。前面的 SQL 写对了只是能跑，索引和事务决定它能不能在生产环境上跑。

### 10.1 索引是什么

没有索引，`WHERE username = 'alice'` 要**全表扫描** —— 从第一行读到最后一行。100 万行就读 100 万行。

有索引，MySQL 把 `username` 单独拿出来排好序，组织成一棵 **B+ 树**：

```
                    [ carol | erin ]                 ← 根节点（常驻内存）
                   /       |       \
       [alice|bob]    [carol|dave]   [erin|frank|grace]   ← 叶子节点
          ↓   ↓          ↓    ↓          ↓    ↓    ↓
        主键值…        主键值…         主键值…            ← 指向数据行
```

查 `alice` 只需：读根节点 → 读中间节点 → 读叶子节点，**3 次磁盘 I/O**。B+ 树的高度增长极慢，百万级数据通常只有 3 层，千万级 4 层。这就是索引的全部魔法：**把 O(n) 变成 O(log n)**。

B+ 树的两个设计要点，解释了很多索引行为：

1. **只有叶子节点存数据**，中间节点只存索引值 —— 所以一个节点能放更多索引值，树更矮。
2. **叶子节点之间用链表连起来，且有序** —— 所以 `BETWEEN`、`>`、`ORDER BY` 能走索引（找到起点后顺着链表扫），而这也是为什么 `LIKE '%xx'` 不能走索引：不知道起点在哪。

### 10.2 聚簇索引与回表

InnoDB 里**主键索引的叶子节点直接存整行数据**，这叫聚簇索引（clustered index）。其他索引（二级索引）的叶子节点只存**主键值**。

于是 `SELECT * FROM users WHERE city = '北京'` 实际走了两步：

```
① 在 idx_city_age 里找到 city='北京' 的三个主键值 → 1, 3, 6
② 拿这三个主键值回到主键索引里，各查一次取出整行    ← 这一步叫「回表」
```

**回表是二级索引查询的主要成本。** 由此得出两个重要推论：

**推论一：主键要小、要单调递增。** 二级索引都存了主键值，主键越大（比如用 UUID 字符串做主键）所有二级索引都跟着变大。而主键不递增会导致插入时在 B+ 树中间插入、引发**页分裂**，性能骤降。所以 `BIGINT AUTO_INCREMENT` 是最优解。

**推论二：覆盖索引能免掉回表。**

```sql
-- 需要回表：要取 username，索引里没有
SELECT username FROM users WHERE city = '北京';

-- 不用回表：city 和 age 都在 idx_city_age 里，读完索引就够了
SELECT city, age FROM users WHERE city = '北京';
```

第二条在 `EXPLAIN` 里会显示 `Using index`，这就是「覆盖索引」。它也是第 7.1 节说「不要 `SELECT *`」的技术原因。

### 10.3 索引的种类

```sql
CREATE INDEX idx_city ON users(city);                    -- 普通索引
CREATE UNIQUE INDEX uk_email ON users(email);            -- 唯一索引（兼约束）
CREATE INDEX idx_city_age_status ON users(city, age, status);  -- 联合索引
SHOW INDEX FROM users;                                   -- 查看现有索引
DROP INDEX idx_city ON users;
```

**联合索引是实战里最重要的一种**，因为一张表的索引数量应该受控（每个索引都要占空间、都会拖慢写入），用联合索引覆盖多个查询比建一堆单列索引划算。

### 10.4 最左前缀原则

联合索引 `(city, age, status)` 可以想象成一本按「城市 → 年龄 → 状态」三级排序的电话簿。能用它的前提是**从最左边开始连续地用**。

| 查询条件 | 用到索引的部分 | 能走索引吗 |
|---|---|---|
| `WHERE city='北京'` | city | ✓ |
| `WHERE city='北京' AND age=28` | city, age | ✓ |
| `WHERE city='北京' AND age=28 AND status=1` | 全部三列 | ✓ |
| `WHERE city='北京' AND status=1` | **只有 city** | 部分 ✓（status 用不上，要在结果里逐行筛） |
| `WHERE age=28` | 无 | ✗ 全表扫描 |
| `WHERE age=28 AND status=1` | 无 | ✗ 全表扫描 |
| `WHERE city='北京' AND age>28 AND status=1` | city, age | 部分 ✓（**范围查询之后的列用不上了**） |

最后一行特别重要：**范围查询（`>`、`<`、`BETWEEN`、`LIKE 'x%'`）会中断后面列的索引使用**。因为 `age` 一旦是范围，它后面的 `status` 在索引里就不再有序了。

**由此得出联合索引的列顺序原则：等值查询的列放前面，范围查询的列放最后。**

```sql
-- ✗ created_at 是范围，放中间导致 status 用不上
KEY idx_bad (user_id, created_at, status)
-- 查询：WHERE user_id=1 AND created_at > '2026-11-01' AND status='PAID'

-- ✓ 两个等值列在前，范围列在后
KEY idx_good (user_id, status, created_at)
```

另外：**`WHERE` 里条件的书写顺序不影响索引使用**。`WHERE age=28 AND city='北京'` 和 `WHERE city='北京' AND age=28` 完全等价，优化器会自己调整顺序去匹配索引。不用纠结。

### 10.5 EXPLAIN 怎么读

```sql
EXPLAIN SELECT * FROM users WHERE city = '北京' AND age = 28;
```

```
-- 示意输出
+----+-------------+-------+------+---------------+--------------+---------+-------------+------+-------+
| id | select_type | table | type | possible_keys | key          | key_len | ref         | rows | Extra |
+----+-------------+-------+------+---------------+--------------+---------+-------------+------+-------+
|  1 | SIMPLE      | users | ref  | idx_city_age  | idx_city_age | 128     | const,const |    1 | NULL  |
+----+-------------+-------+------+---------------+--------------+---------+-------------+------+-------+
```

**只看三列就够了：`type`、`key`、`rows`。**

`type` 是访问方式，从好到坏：

| type | 含义 | 评价 |
|---|---|---|
| `system` / `const` | 通过主键或唯一键定位到**最多一行** | 最优 |
| `eq_ref` | JOIN 时用主键/唯一键关联，每次匹配一行 | 很好 |
| `ref` | 用非唯一索引匹配，可能多行 | 好，常见目标 |
| `range` | 索引范围扫描（`>`、`BETWEEN`、`IN`） | 可接受 |
| `index` | **扫描整棵索引树**（没回表但全扫了） | 偏慢 |
| `ALL` | **全表扫描** | 必须优化 |

目标：**线上 SQL 不能出现 `ALL`**（除了几十行的小配置表）。

`key` 是实际用到的索引，`NULL` 表示没用上任何索引。`possible_keys` 有值但 `key` 是 `NULL`，说明优化器觉得走索引还不如全表扫 —— 通常是因为表太小，或者要取的行占比太高（超过大约 20%～30% 时全表扫反而更快）。

`rows` 是**预估**要扫描的行数（不是返回行数）。这个数字和你期望返回的行数差了几个数量级，就说明索引没选好。

`Extra` 里几个要认识的值：

| Extra | 含义 |
|---|---|
| `Using index` | **覆盖索引**，不用回表，好 |
| `Using where` | 存储引擎取出行后还要在 server 层过滤 |
| `Using filesort` | **排序没法走索引，要额外排序** —— 考虑给 `ORDER BY` 的列建索引 |
| `Using temporary` | **建了临时表**（常见于 `GROUP BY` 没索引）—— 要优化 |
| `Using index condition` | 索引下推（ICP），把过滤下推到存储引擎，是优化 |

加索引前后的对比，是最能说明问题的：

```sql
-- 加索引前（假设 idx_city_age 不存在）
EXPLAIN SELECT * FROM users WHERE city = '北京';
-- type: ALL,  key: NULL,         rows: 100000

CREATE INDEX idx_city_age ON users(city, age);

-- 加索引后
EXPLAIN SELECT * FROM users WHERE city = '北京';
-- type: ref,  key: idx_city_age, rows: 320
```

### 10.6 索引失效的八种写法

建了索引不等于用上索引。下面这些写法会让索引白建：

**① 对索引列做运算或用函数**

```sql
WHERE age + 1 = 30                        -- ✗ 失效
WHERE age = 29                            -- ✓ 把运算挪到右边

WHERE YEAR(created_at) = 2026             -- ✗ 失效（这个最常见）
WHERE created_at >= '2026-01-01'
  AND created_at <  '2027-01-01'          -- ✓ 改成范围
```

索引里存的是 `age` 的值，不是 `age+1` 的值，所以没法用。按年/月查询时尤其要注意，`YEAR()`、`DATE()`、`DATE_FORMAT()` 包住索引列就全废了。

**② 隐式类型转换**

```sql
-- username 是 VARCHAR，传数字进去
WHERE username = 123                      -- ✗ 失效，MySQL 把列转成数字再比
WHERE username = '123'                    -- ✓

-- 反过来：id 是 BIGINT，传字符串
WHERE id = '5'                            -- ✓ 这个不失效，字符串转数字
```

规则是**字符串列和数字比较时，MySQL 把「列」转成数字**（而不是把数字转成字符串），一旦列被转换，索引就用不上了。这个坑在 Java 侧特别容易踩 —— 手机号字段存成 `VARCHAR` 却传了 `long`。

**③ 字符集或排序规则不一致的 JOIN**

两张表的关联字段一个是 `utf8mb4` 一个是 `utf8mb3`，JOIN 时要转换，索引失效。这就是第 2.3 节强调全库统一字符集的实际收益。

**④ `LIKE` 以 `%` 开头**

```sql
WHERE username LIKE 'ali%'                -- ✓ 能用索引
WHERE username LIKE '%ali'                -- ✗ 失效
WHERE username LIKE '%ali%'               -- ✗ 失效
```

需要「包含」语义的搜索，用全文索引（`FULLTEXT`）或者上 Elasticsearch，不要指望 B+ 树。

**⑤ `OR` 两边有一边没索引**

```sql
WHERE city = '北京' OR nickname = '爱丽丝'   -- ✗ nickname 无索引 → 整条失效
WHERE city = '北京' OR age = 28             -- ✓ 两边都在索引里
```

一边没索引，MySQL 反正要全表扫一遍才能确定另一边，于是干脆全表扫。改法是拆成两个查询 `UNION ALL`。

**⑥ 不等于、`NOT IN`、`IS NOT NULL` 常常失效**

```sql
WHERE status != 1                          -- 通常失效
WHERE city NOT IN ('北京', '上海')          -- 通常失效
```

"不等于某值"往往匹配大部分行，优化器算下来全表扫更便宜。这不算 bug，是正确的选择。

**⑦ 违反最左前缀**（见 10.4）

**⑧ 索引列区分度太低**

给 `status`（只有 0/1 两个值）建索引基本没用 —— 查 `status=1` 命中一半的行，走索引还要回表，不如全表扫。**区分度 = 不同值的数量 / 总行数**，低于 0.1 就别单独建索引了：

```sql
SELECT COUNT(DISTINCT status) / COUNT(*) FROM users;
```

性别、状态、是否删除这类字段，应该作为联合索引的**非首列**出现，而不是单独建索引。

### 10.7 事务：ACID

事务就是**一组要么全成功要么全失败的操作**。经典例子是转账：

```sql
START TRANSACTION;                                           -- 或 BEGIN
UPDATE users SET balance = balance - 100 WHERE id = 1;
UPDATE users SET balance = balance + 100 WHERE id = 2;
COMMIT;                                                      -- 或 ROLLBACK
```

中间任何一步失败，`ROLLBACK` 让两条 `UPDATE` 都像没发生过。

ACID 四个字母：

| 字母 | 名称 | 意思 | 靠什么实现 |
|---|---|---|---|
| **A** | 原子性 Atomicity | 全成功或全失败，没有中间态 | **undo log**（记录修改前的值，用于回滚） |
| **C** | 一致性 Consistency | 事务前后数据都满足约束（余额不为负等） | 由其他三个 + 约束共同保证 |
| **I** | 隔离性 Isolation | 并发事务之间互不干扰 | **锁 + MVCC** |
| **D** | 持久性 Durability | 提交后即使断电也不丢 | **redo log**（先写日志再写数据页） |

**MySQL 默认是自动提交的**（`autocommit = 1`），每条单独的 SQL 都是一个事务，执行完立刻提交。所以不显式 `BEGIN`，就没有"把两条语句绑在一起"的效果 —— 这正是第 17 节 Java 端必须 `setAutoCommit(false)` 的原因。

```sql
SELECT @@autocommit;        -- 1
SET autocommit = 0;         -- 关掉后需要手动 COMMIT
```

**保存点**可以做部分回滚：

```sql
START TRANSACTION;
INSERT INTO orders (order_no, user_id, amount) VALUES ('NO_A', 1, 100);
SAVEPOINT sp1;
INSERT INTO orders (order_no, user_id, amount) VALUES ('NO_B', 1, 200);
ROLLBACK TO SAVEPOINT sp1;      -- 只撤销 NO_B，NO_A 还在
COMMIT;                          -- 最终只有 NO_A 入库
```

**注意：DDL 语句会隐式提交事务。** 在事务中间执行 `CREATE TABLE`、`ALTER TABLE`、`TRUNCATE`，前面的操作会被立刻提交，之后再 `ROLLBACK` 也回不去了。所以事务里只放 DML。

### 10.8 四种隔离级别与三类问题

并发事务会产生三类读问题：

| 问题 | 场景 |
|---|---|
| **脏读** Dirty Read | 读到了别的事务**还没提交**的修改，而对方随后回滚了 —— 读到的是根本不存在的数据 |
| **不可重复读** Non-repeatable Read | 同一个事务里**两次读同一行**，值不一样（别人中间改了并提交） |
| **幻读** Phantom Read | 同一个事务里**两次读同一范围**，第二次多出了行（别人中间插入并提交） |

不可重复读针对的是 **UPDATE**，幻读针对的是 **INSERT**，这是两者的区别。

四种隔离级别就是用性能换安全的四档：

| 隔离级别 | 脏读 | 不可重复读 | 幻读 | 说明 |
|---|---|---|---|---|
| `READ UNCOMMITTED` 读未提交 | ✗ 可能 | ✗ 可能 | ✗ 可能 | 几乎没人用 |
| `READ COMMITTED` 读已提交 | ✓ 避免 | ✗ 可能 | ✗ 可能 | **Oracle / PostgreSQL 默认**，很多公司把 MySQL 也改成这个 |
| `REPEATABLE READ` 可重复读 | ✓ | ✓ 避免 | ✓ 基本避免 | **MySQL 默认** |
| `SERIALIZABLE` 串行化 | ✓ | ✓ | ✓ | 全加锁，并发基本没了 |

```sql
SELECT @@transaction_isolation;                                  -- 查当前级别
SET SESSION TRANSACTION ISOLATION LEVEL READ COMMITTED;          -- 只改当前连接
SET GLOBAL  TRANSACTION ISOLATION LEVEL READ COMMITTED;          -- 改全局（对新连接生效）
```

**MySQL 的 `REPEATABLE READ` 能避免幻读，这点和标准 SQL 定义不同。** 标准里 RR 是允许幻读的，MySQL 靠 **MVCC（快照读）+ 间隙锁（当前读）** 把它也堵上了。

### 10.9 两个 session 复现隔离级别

> 下面是实验的操作步骤，**输出为示意**。开两个终端各连一次 MySQL，按时间顺序交替执行。

**实验一：不可重复读（在 `READ COMMITTED` 下出现）**

| 时刻 | Session A | Session B |
|---|---|---|
| T1 | `SET SESSION TRANSACTION ISOLATION LEVEL READ COMMITTED;`<br>`BEGIN;` | |
| T2 | `SELECT balance FROM users WHERE id=1;`<br>→ `1000.00` | |
| T3 | | `BEGIN;`<br>`UPDATE users SET balance=2000 WHERE id=1;`<br>`COMMIT;` |
| T4 | `SELECT balance FROM users WHERE id=1;`<br>→ **`2000.00`** ← 同一事务里两次读不一样 | |
| T5 | `COMMIT;` | |

**实验二：可重复读（MySQL 默认的 `REPEATABLE READ`）**

| 时刻 | Session A | Session B |
|---|---|---|
| T1 | `SET SESSION TRANSACTION ISOLATION LEVEL REPEATABLE READ;`<br>`BEGIN;` | |
| T2 | `SELECT balance FROM users WHERE id=1;`<br>→ `1000.00` | |
| T3 | | `BEGIN;`<br>`UPDATE users SET balance=3000 WHERE id=1;`<br>`COMMIT;` |
| T4 | `SELECT balance FROM users WHERE id=1;`<br>→ **`1000.00`** ← 仍是旧值，读的是事务开始时的快照 | |
| T5 | `COMMIT;`<br>`SELECT balance FROM users WHERE id=1;`<br>→ `3000.00` ← 事务结束后才看到 | |

这里有个**反直觉但很重要**的现象：T4 读到 1000，但如果此时 Session A 执行 `UPDATE users SET balance = balance + 1 WHERE id=1`，结果会是 **3001 而不是 1001**。

因为：

- **快照读**（普通 `SELECT`）读的是事务开始时的一致性视图（MVCC）
- **当前读**（`UPDATE` / `DELETE` / `SELECT ... FOR UPDATE` / `SELECT ... LOCK IN SHARE MODE`）读的是**最新已提交的值**

这个「读到 1000 却基于 3000 更新」的现象叫**丢失更新**，也正是第 6.4 节强调「扣减要写成 `balance = balance - 50 WHERE balance >= 50`」而不是「先查再写」的根本原因。想在读的时候就锁住，要显式用当前读：

```sql
BEGIN;
SELECT balance FROM users WHERE id = 1 FOR UPDATE;    -- 加排他锁，别人改不了也读不走
UPDATE users SET balance = balance - 100 WHERE id = 1;
COMMIT;
```

### 10.10 锁与死锁

InnoDB 的锁，按粒度分：

| 锁 | 锁住什么 | 何时用 |
|---|---|---|
| **行锁** Record Lock | 一条具体的索引记录 | `WHERE id = 1` 这类精确命中 |
| **间隙锁** Gap Lock | 两条记录**之间的空隙**（不含记录本身） | RR 级别下防止幻读 |
| **临键锁** Next-Key Lock | 行锁 + 前面的间隙（左开右闭区间） | RR 下范围查询的默认锁 |
| **表锁** Table Lock | 整张表 | **`WHERE` 条件没走索引时会退化成这个** |

最后一行是重点：**`UPDATE ... WHERE 没有索引的列 = x` 会锁住全表**。因为 InnoDB 的行锁是加在索引上的，没有索引就只能把所有行都锁住。这是线上「一条 UPDATE 把整个系统卡死」的常见原因。所以**事务里的 `UPDATE` / `DELETE`，`WHERE` 条件必须走索引**。

**死锁**是两个事务互相等对方的锁：

| 时刻 | Session A | Session B |
|---|---|---|
| T1 | `BEGIN;`<br>`UPDATE users SET balance=balance-100 WHERE id=1;` ← 锁住 id=1 | |
| T2 | | `BEGIN;`<br>`UPDATE users SET balance=balance-100 WHERE id=2;` ← 锁住 id=2 |
| T3 | `UPDATE users SET balance=balance+100 WHERE id=2;` ← **等 B 释放** | |
| T4 | | `UPDATE users SET balance=balance+100 WHERE id=1;` ← **等 A 释放，死锁** |

InnoDB 会自动检测并**回滚其中一个事务**：

```
-- 示意输出（被回滚的那一方收到）
ERROR 1213 (40001): Deadlock found when trying to get lock; try restarting transaction
```

```sql
SHOW ENGINE INNODB STATUS\G      -- 看 LATEST DETECTED DEADLOCK 段落，有完整现场
```

**三条避免死锁的实用规则：**

1. **多个事务按同一顺序访问资源。** 上面的例子里，如果两个事务都约定「先操作小 id 再操作大 id」，就不会死锁。转账场景可以这样写：

   ```java
   long first  = Math.min(fromId, toId);
   long second = Math.max(fromId, toId);
   // 按 first → second 的顺序更新
   ```

2. **事务尽量短。** 不要在事务里发 HTTP 请求、读文件、做复杂计算。持锁时间越短，冲突概率越低。

3. **`SQLState = "40001"` 的异常要重试。** 死锁被回滚的那一方重新执行一遍通常就成功了，这是正常的业务逻辑而不是 bug。第 21 节有重试代码。

---

# 第二部分：Java 操作数据库（JDBC）

## 11. JDBC 是什么：五个接口撑起一切

JDBC（Java Database Connectivity）是 **JDK 自带的一套接口**，位于 `java.sql` 包。它只定义「怎么操作数据库」，具体实现由各家数据库厂商提供 —— 这个实现就叫**驱动**（driver）。

```
你的代码
   ↓  只依赖 java.sql.* 接口
java.sql.Connection / PreparedStatement / ResultSet     ← JDK 提供的接口
   ↓  运行时由 SPI 找到实现
mysql-connector-j.jar（com.mysql.cj.jdbc.*）            ← MySQL 提供的实现
   ↓  MySQL 通信协议
MySQL Server
```

这个分层的实际收益是：**把 MySQL 换成 PostgreSQL，只要换 jar 和连接 URL，Java 代码不用改**（前提是 SQL 本身是通用的）。

要掌握的接口只有五个：

| 接口 | 作用 | 怎么来的 |
|---|---|---|
| `DriverManager` | 工具类，按 URL 找到合适的驱动并建连接 | 静态方法 `getConnection()` |
| `DataSource` | 连接池的标准接口，**生产环境用这个代替 `DriverManager`** | 由连接池实现（第 19 节） |
| `Connection` | 一条数据库连接，也是**事务的边界** | `DriverManager.getConnection()` |
| `PreparedStatement` | 一条预编译 SQL，带 `?` 参数 | `conn.prepareStatement(sql)` |
| `ResultSet` | 查询结果集，一个可以往前走的游标 | `ps.executeQuery()` |

它们之间是严格的**父子创建关系**：`Connection` 造 `PreparedStatement`，`PreparedStatement` 造 `ResultSet`。关闭时要**反向**关（第 16 节）。

完整的最小流程，六步：

```java
// ① 拿连接
try (Connection conn = DriverManager.getConnection(URL, USER, PASSWORD);
     // ② 准备 SQL
     PreparedStatement ps = conn.prepareStatement("SELECT id, username FROM users WHERE city = ?")) {
    // ③ 设参数（下标从 1 开始）
    ps.setString(1, "北京");
    // ④ 执行
    try (ResultSet rs = ps.executeQuery()) {
        // ⑤ 遍历
        while (rs.next()) {
            System.out.println(rs.getLong("id") + " " + rs.getString("username"));
        }
    }
}   // ⑥ try-with-resources 自动关闭，顺序和声明相反
```

**为什么不需要 `Class.forName("com.mysql.cj.jdbc.Driver")`？**

几乎所有老教程都有这一行，它在今天是**多余的**。JDBC 4.0（Java 6，2006 年）引入了 SPI 自动发现机制：驱动 jar 里有个 `META-INF/services/java.sql.Driver` 文件，内容就是驱动类的全名。`DriverManager` 第一次被使用时会扫描 classpath 上所有这个文件并自动注册。

```bash
# 验证一下：jar 里确实有这个文件
unzip -p lib/mysql-connector-j-26.10.0.jar META-INF/services/java.sql.Driver
# → com.mysql.cj.jdbc.Driver
```

所以写 `Class.forName` 没有坏处（幂等的），但**没有必要**。真正会出问题的是另一件事：还在用老的类名 `com.mysql.jdbc.Driver`。Connector/J 8.0 起类名改成了 `com.mysql.cj.jdbc.Driver`（`cj` 是 Connector/J 的缩写），用老名字会抛 `ClassNotFoundException`。

---

## 12. 第一个连接：驱动与 URL

### 12.1 把 jar 放进来

本仓库的 demo 不用 Maven/Gradle，jar 手动放 `demo/jdbc/lib/`：

```bash
cd demo/jdbc/lib
curl -O https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/26.10.0/mysql-connector-j-26.10.0.jar
```

编译和运行都要把 jar 加到 classpath：

```bash
cd demo/jdbc
javac -encoding UTF-8 -cp 'lib/*' -d build s12_connect/*.java
java -cp 'lib/*:build' ConnectDemo
```

两个容易错的点：

1. **`lib/*` 必须用单引号包起来**，否则 zsh 会先把 `*` 展开成文件名列表，classpath 就错了。
2. **`-cp 'lib/*'` 里的 `*` 是 Java 的特殊语法**，表示「该目录下所有 jar」，不是 shell 通配符。它**不递归**子目录。

**版本怎么选**（已核对 Maven Central 与官方文档）：

| 事项 | 结论 |
|---|---|
| Maven 坐标 | `com.mysql:mysql-connector-j` —— 老坐标 `mysql:mysql-connector-java` 已废弃 |
| 最新版本 | **26.10.0**（2026-10-21）。8.4 之后 Oracle 改用年月编号，26.10 接替 9.7 系列，官方推荐用于生产 |
| 编译所需 JDK | JDK 8 或更高即可，本机 JDK 21 没问题 |
| 服务器要求 | 26.10 面向 MySQL Server 8.4 及以上；本机是 8.4.11，匹配 |

> 来源：[Maven Central · mysql-connector-j](https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/) 与 [MySQL Connector/J 版本兼容性文档](https://dev.mysql.com/doc/connector-j/en/connector-j-versions.html)。内容已改写以符合授权要求。

### 12.2 连接 URL

格式：

```
jdbc:mysql://主机:端口/库名?参数1=值1&参数2=值2
```

一个可以直接用的本地开发配置：

```
jdbc:mysql://127.0.0.1:3306/java_basics?sslMode=DISABLED&allowPublicKeyRetrieval=true&characterEncoding=UTF-8&connectionTimeZone=Asia/Shanghai&rewriteBatchedStatements=true
```

参数逐个说明：

| 参数 | 值 | 为什么要它 |
|---|---|---|
| `sslMode` | `DISABLED` | 本地开发关掉 TLS。**取代了已废弃的 `useSSL`** —— 官方文档说明 `useSSL=false` 现在会被翻译成 `sslMode=DISABLED`，老参数仍能用但不该再写。**生产环境应该用 `REQUIRED` 或 `VERIFY_CA`** |
| `allowPublicKeyRetrieval` | `true` | `caching_sha2_password` 首次认证需要服务器的 RSA 公钥；连接不加密时驱动默认不肯去取，会报 `Public Key Retrieval is not allowed`。**只在本地开发开，生产环境开着等于给中间人留口子** |
| `characterEncoding` | `UTF-8` | 客户端编码，映射到服务端的 `utf8mb4`。Connector/J 8.0+ 默认已经是它，显式写出来更稳 |
| `connectionTimeZone` | `Asia/Shanghai` | **取代老的 `serverTimezone`**（Connector/J 8.0.23 换了整套时区转换机制）。不设会在服务器时区和 JVM 时区不一致时产生 8 小时偏差 |
| `rewriteBatchedStatements` | `true` | 让 `addBatch` 真正合并成一条多值 SQL。**不开这个参数，批处理几乎没有加速**（第 18 节有数据） |
| `useAffectedRows` | 默认 `false` | 影响 `executeUpdate()` 的返回值语义（第 14 节） |
| `connectTimeout` / `socketTimeout` | 毫秒 | 生产环境必配，否则网络故障时线程会**无限期挂住** |

### 12.3 密码不要写在代码里

```java
// ✗ 别这样 —— 提交到 git 就泄露了，而且改配置要重新编译
String url = "jdbc:mysql://127.0.0.1:3306/java_basics";
String password = "你的密码";   // 连反面示例里也别填真实密码
```

放到配置文件里，配置文件加进 `.gitignore`，仓库里只提交一份不含真实密码的 `.example`：

```properties
# demo/jdbc/db.properties（这个文件不提交）
jdbc.url=jdbc:mysql://127.0.0.1:3306/java_basics?sslMode=DISABLED&allowPublicKeyRetrieval=true&characterEncoding=UTF-8&connectionTimeZone=Asia/Shanghai&rewriteBatchedStatements=true
jdbc.username=root
jdbc.password=你的密码
```

```java
public final class DbConfig {
    private static final Properties P = new Properties();

    static {
        // 先找 classpath，再找工作目录，都没有就报错说清楚缺什么
        try (InputStream in = DbConfig.class.getResourceAsStream("/db.properties")) {
            if (in != null) {
                P.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            } else {
                Path local = Path.of("db.properties");
                if (!Files.exists(local)) {
                    throw new IllegalStateException(
                        "找不到 db.properties，请复制 db.properties.example 并填入密码");
                }
                try (Reader r = Files.newBufferedReader(local, StandardCharsets.UTF_8)) {
                    P.load(r);
                }
            }
        } catch (IOException e) {
            throw new UncheckedIOException("读取 db.properties 失败", e);
        }
    }

    public static String url()      { return require("jdbc.url"); }
    public static String username() { return require("jdbc.username"); }
    public static String password() { return require("jdbc.password"); }

    private static String require(String key) {
        String v = P.getProperty(key);
        if (v == null || v.isBlank()) {
            throw new IllegalStateException("db.properties 缺少配置项: " + key);
        }
        return v;
    }

    private DbConfig() {}
}
```

更进一步，生产环境从**环境变量**或密钥管理服务读，连配置文件都不落盘：

```java
String password = System.getenv("DB_PASSWORD");
```

### 12.4 第一个程序

完整代码：[`demo/jdbc/s12_connect/ConnectDemo.java`](demo/jdbc/s12_connect/ConnectDemo.java)

```java
public class ConnectDemo {
    public static void main(String[] args) throws Exception {
        long t0 = System.nanoTime();
        try (Connection conn = DriverManager.getConnection(
                DbConfig.url(), DbConfig.username(), DbConfig.password())) {

            long cost = (System.nanoTime() - t0) / 1_000_000;
            DatabaseMetaData meta = conn.getMetaData();

            System.out.println("建连接耗时      : " + cost + " ms");
            System.out.println("数据库          : " + meta.getDatabaseProductName()
                                                    + " " + meta.getDatabaseProductVersion());
            System.out.println("驱动            : " + meta.getDriverName()
                                                    + " " + meta.getDriverVersion());
            System.out.println("当前库          : " + conn.getCatalog());
            System.out.println("自动提交        : " + conn.getAutoCommit());
            System.out.println("隔离级别        : " + isolationName(conn.getTransactionIsolation()));

            try (Statement st = conn.createStatement();
                 ResultSet rs = st.executeQuery("SELECT NOW(), @@time_zone")) {
                rs.next();
                System.out.println("服务器时间      : " + rs.getString(1));
                System.out.println("服务器时区      : " + rs.getString(2));
            }
        }
    }

    static String isolationName(int level) {
        return switch (level) {
            case Connection.TRANSACTION_READ_UNCOMMITTED -> "READ_UNCOMMITTED";
            case Connection.TRANSACTION_READ_COMMITTED   -> "READ_COMMITTED";
            case Connection.TRANSACTION_REPEATABLE_READ  -> "REPEATABLE_READ";
            case Connection.TRANSACTION_SERIALIZABLE     -> "SERIALIZABLE";
            default -> "UNKNOWN(" + level + ")";
        };
    }
}
```

```
// 示意输出
建连接耗时      : 143 ms
数据库          : MySQL 8.4.11
驱动            : MySQL Connector/J mysql-connector-j-26.10.0
当前库          : java_basics
自动提交        : true
隔离级别        : REPEATABLE_READ
服务器时间      : 2026-12-03 10:24:37
服务器时区      : +08:00
```

记住那个 **143 ms** —— 建立一条连接要走 TCP 三次握手 + MySQL 认证握手，是毫秒级的重操作。第 19 节讲连接池时会再用到这个数字。

**连不上时的三个高频报错：**

| 报错 | 原因 | 怎么办 |
|---|---|---|
| `Communications link failure` | 服务没启动、端口不对、`bind-address` 不含你的来源 IP | 先用 `mysql -u root -p` 命令行确认服务端正常 |
| `Public Key Retrieval is not allowed` | `caching_sha2_password` + 未加密连接 + 没开公钥获取 | URL 加 `allowPublicKeyRetrieval=true` |
| `Access denied for user 'root'@'localhost'` | 密码错，或该账号的认证插件在 8.4 上已不加载 | 核对密码；若账号还在用 `mysql_native_password`，改成 `caching_sha2_password`（见 2.3） |

---

## 13. PreparedStatement 与 SQL 注入

JDBC 有两种执行 SQL 的方式。**结论先给：永远用 `PreparedStatement`。** 下面解释为什么。

### 13.1 Statement：字符串拼接

```java
// ✗ 绝对不要这样写
String sql = "SELECT * FROM users WHERE username = '" + username
           + "' AND password = '" + password + "'";
Statement st = conn.createStatement();
ResultSet rs = st.executeQuery(sql);
```

### 13.2 注入是怎么发生的

正常输入 `alice` / `123456`，拼出来的 SQL 是：

```sql
SELECT * FROM users WHERE username = 'alice' AND password = '123456'
```

现在用户名输入 `' OR '1'='1' -- `（注意末尾有个空格），拼出来变成：

```sql
SELECT * FROM users WHERE username = '' OR '1'='1' -- ' AND password = 'xxx'
```

`--` 是 SQL 行注释，它把后面的密码判断整段注释掉了，剩下的条件是 `username = '' OR '1'='1'` —— **恒为真**。于是：

```
// 示意输出（demo/jdbc/s13_prepared/SqlInjectionDemo.java）
=== 用 Statement 拼接 ===
[正常输入] username=alice, password=hash_x
  SQL: SELECT * FROM users WHERE username = 'alice' AND password = 'hash_x'
  命中 1 行: alice

[注入输入] username=' OR '1'='1' -- , password=whatever
  SQL: SELECT * FROM users WHERE username = '' OR '1'='1' -- ' AND password = 'whatever'
  命中 7 行: alice, bob, carol, dave, erin, frank, grace
  ⚠ 不知道任何密码就登录成功了，而且拿到了全表数据

=== 用 PreparedStatement ===
[正常输入] username=alice, password=hash_x
  命中 1 行: alice

[注入输入] username=' OR '1'='1' -- , password=whatever
  命中 0 行
  ✓ 整个字符串被当作一个普通的用户名去匹配，没有这个用户
```

注入能做的远不止绕过登录。把 `username` 换成 `' UNION SELECT ... -- ` 可以读任意表（包括 `mysql.user`），换成 `'; DROP TABLE users; -- ` 在允许多语句的连接上可以直接删库。

### 13.3 PreparedStatement 为什么能防住

```java
// ✓ 正确写法
String sql = "SELECT * FROM users WHERE username = ? AND password = ?";
try (PreparedStatement ps = conn.prepareStatement(sql)) {
    ps.setString(1, username);
    ps.setString(2, password);
    try (ResultSet rs = ps.executeQuery()) { ... }
}
```

关键在于 **SQL 的结构和数据是分两次发给服务器的**：

```
① conn.prepareStatement(sql)  → 把带 ? 的 SQL 模板发给 MySQL，MySQL 解析、生成执行计划
② ps.setString(1, "' OR '1'='1' -- ")
   ps.executeQuery()           → 只把参数值发过去，填到 ? 的位置上
```

第 ① 步 MySQL 看到的 SQL 里 `?` 已经是一个确定的「参数占位」，整条语句的语法树已经定型。第 ② 步传过去的值**只能是一个值**，没有任何机会变成语法结构的一部分。所以不管传什么字符串，它都只是一个字符串 —— 引号、`--`、分号全都失去特殊含义。

**这不是转义，是根本不走同一条路。** 这也是为什么「自己写个函数把单引号替换成两个单引号」这种做法不可靠：转义规则和字符集相关，总有绕过的办法。

### 13.4 另外两个好处

**好处一：预编译缓存。** 同一条 SQL 模板执行 1000 次（参数不同），MySQL 只需解析和生成执行计划一次。要真正享受到这个收益，URL 上得开：

```
cachePrepStmts=true&prepStmtCacheSize=250&prepStmtCacheSqlLimit=2048&useServerPrepStmts=true
```

> 不开 `useServerPrepStmts` 时，Connector/J 做的是**客户端预编译** —— 在驱动里把参数拼进 SQL 再发给服务器。**防注入效果一样**（驱动按字符集正确转义），但没有服务端执行计划缓存的收益。

**好处二：类型处理不用操心。** 日期、`BigDecimal`、`byte[]`、`null` 全都有对应的 `setXxx`，不需要你拼格式：

```java
ps.setLong(1, 100L);
ps.setString(2, "alice");
ps.setBigDecimal(3, new BigDecimal("199.00"));
ps.setObject(4, LocalDateTime.now());        // JDBC 4.2+，直接认 java.time
ps.setNull(5, Types.INTEGER);                // 显式写 NULL
ps.setBoolean(6, true);
```

### 13.5 四个使用细节

**① 参数下标从 1 开始，不是 0**

```java
ps.setString(0, "alice");   // ✗ 抛 SQLException: Parameter index out of range
ps.setString(1, "alice");   // ✓
```

JDBC 里凡是「位置」都从 1 开始（参数下标、`ResultSet` 列下标）。这是 JDBC 跟 Java 其他 API 最格格不入的一点，记住就好。

**② 必须给每个 `?` 都设值**，漏一个会报 `No value specified for parameter 2`。

**③ `?` 只能占「值」的位置，不能占表名、列名、关键字**

```java
conn.prepareStatement("SELECT * FROM ?");                        // ✗
conn.prepareStatement("SELECT * FROM users ORDER BY ?");          // ✗ 不会报错但行为不对
conn.prepareStatement("SELECT * FROM users ORDER BY ? DESC");     // ✗
```

排序字段要动态，只能拼字符串 —— 这时**必须用白名单**，不能直接把前端传的字段名拼进去：

```java
// ✓ 白名单：只允许这几个值，其他一律拒绝
private static final Set<String> SORTABLE = Set.of("id", "username", "balance", "created_at");

String orderBy = SORTABLE.contains(field) ? field : "id";
String dir = "desc".equalsIgnoreCase(direction) ? "DESC" : "ASC";
String sql = "SELECT * FROM users ORDER BY " + orderBy + " " + dir + " LIMIT ?";
```

**④ `IN (?)` 不能传集合**

```java
// ✗ 这样传进去是一个字符串 "1,2,3"，匹配不到任何行
ps.setString(1, "1,2,3");
conn.prepareStatement("SELECT * FROM users WHERE id IN (?)");
```

得按集合大小动态生成占位符个数：

```java
List<Long> ids = List.of(1L, 3L, 5L);
String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
String sql = "SELECT * FROM users WHERE id IN (" + placeholders + ")";
//                              → SELECT * FROM users WHERE id IN (?,?,?)
try (PreparedStatement ps = conn.prepareStatement(sql)) {
    for (int i = 0; i < ids.size(); i++) {
        ps.setLong(i + 1, ids.get(i));       // 注意 i+1
    }
    ...
}
```

注意这样做每个不同的集合大小都会产生一条不同的 SQL 模板，会让预编译缓存失效。集合特别大时（几百个 id）考虑改成临时表或分批查。

---

## 14. 增删改查四件事

### 14.1 三个 execute 方法

| 方法 | 用于 | 返回 |
|---|---|---|
| `executeQuery()` | `SELECT` | `ResultSet` |
| `executeUpdate()` | `INSERT` / `UPDATE` / `DELETE` / DDL | `int`，影响行数 |
| `execute()` | 不确定是哪种（比如执行用户输入的 SQL） | `boolean`，`true` 表示有 `ResultSet` |

日常只用前两个。用错会抛异常：对 `SELECT` 调 `executeUpdate()` 报 `Can not issue SELECT via executeUpdate`。

### 14.2 插入并拿到自增主键

这是实际开发里最常见的需求 —— 插入订单后要拿到订单 id 去写明细。

```java
String sql = "INSERT INTO users (username, password, nickname, age, balance, city) "
           + "VALUES (?, ?, ?, ?, ?, ?)";

// 关键：第二个参数告诉驱动「我要自增主键」
try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
    ps.setString(1, "henry");
    ps.setString(2, "hash_h");
    ps.setString(3, "亨利");
    ps.setInt(4, 29);
    ps.setBigDecimal(5, new BigDecimal("500.00"));
    ps.setString(6, "成都");

    int rows = ps.executeUpdate();

    long newId = -1;
    try (ResultSet keys = ps.getGeneratedKeys()) {
        if (keys.next()) {
            newId = keys.getLong(1);        // 只能按下标取，列名不保证
        }
    }
    System.out.println("插入 " + rows + " 行，新 id = " + newId);
}
```

```
// 示意输出
插入 1 行，新 id = 8
```

三个容易错的地方：

1. **忘了 `Statement.RETURN_GENERATED_KEYS`**，`getGeneratedKeys()` 返回空结果集，`keys.next()` 为 `false`。
2. **`getGeneratedKeys()` 要用下标 `1` 取**，不要用 `keys.getLong("id")` —— 这个结果集的列名由驱动决定（MySQL 下叫 `GENERATED_KEY`），用列名不可移植。
3. **批量插入时 `getGeneratedKeys()` 返回多行**，要 `while (keys.next())` 全部取出。但要注意：开了 `rewriteBatchedStatements=true` 后，批量插入的自增主键返回行为会受影响，需要自增步长为 1 才可靠。

### 14.3 更新与 executeUpdate 的返回值

```java
String sql = "UPDATE users SET balance = ?, city = ? WHERE id = ?";
try (PreparedStatement ps = conn.prepareStatement(sql)) {
    ps.setBigDecimal(1, new BigDecimal("1500.00"));
    ps.setString(2, "广州");
    ps.setLong(3, 1L);
    int rows = ps.executeUpdate();
    System.out.println("更新了 " + rows + " 行");
}
```

**返回 0 不一定是没命中。** 回顾第 6.4 节：MySQL 区分 `Rows matched` 和 `Changed`，而 JDBC 默认返回的是 **`Changed`**（真正发生变化的行数）。所以：

```java
// 把 balance 从 1500 改成 1500 —— WHERE 命中了，但值没变
int rows = ps.executeUpdate();     // 返回 0！
```

想让返回值变成「命中行数」，在 URL 上加 `useAffectedRows=true`：

| `useAffectedRows` | `executeUpdate()` 返回 |
|---|---|
| `false`（默认） | 实际改变的行数（MySQL 的 `Changed`） |
| `true` | `WHERE` 命中的行数（MySQL 的 `Rows matched`） |

**所以用影响行数做乐观锁判断时，要想清楚用的是哪个语义。** 常见模式是在 `WHERE` 里带上版本号或状态：

```java
// 状态流转：只有 CREATED 的订单能变成 PAID
String sql = "UPDATE orders SET status='PAID', paid_at=? WHERE id=? AND status='CREATED'";
...
int rows = ps.executeUpdate();
if (rows == 0) {
    // 订单不存在，或者已经被别人支付/取消了 —— 这是业务分支，不是异常
    throw new IllegalStateException("订单状态已变更，支付失败");
}
```

这里返回 0 的两种原因（不存在 / 状态不符）区分不开。真要区分就再查一次，但多数场景下不需要。

### 14.4 查询

```java
String sql = "SELECT id, username, nickname, age, balance, city, created_at "
           + "FROM users WHERE city = ? AND status = ? ORDER BY id";
try (PreparedStatement ps = conn.prepareStatement(sql)) {
    ps.setString(1, "北京");
    ps.setInt(2, 1);
    try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {
            System.out.printf("%d  %-8s %-6s %s%n",
                rs.getLong("id"),
                rs.getString("username"),
                rs.getString("nickname"),
                rs.getBigDecimal("balance"));
        }
    }
}
```

```
// 示意输出
1  alice    爱丽丝  1000.00
3  carol    卡罗尔  0.00
6  frank    弗兰克  80.00
```

### 14.5 删除

```java
try (PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE id = ?")) {
    ps.setLong(1, 8L);
    System.out.println("删除 " + ps.executeUpdate() + " 行");
}
```

**代码里的 `DELETE` / `UPDATE` 永远要带 `WHERE`。** 更保险的做法是把「不带 `WHERE` 的全表操作」在代码层面就堵死 —— 第 20 节的 `DbUtil` 里有一个简单的校验。

---

## 15. ResultSet 与类型映射

### 15.1 游标语义：为什么是 while (rs.next())

`ResultSet` 刚拿到时，游标在**第一行之前**，不是第一行上。

```
初始位置 →  ┌─────────────┐
            │  (行前)     │   ← rs.next() 之前在这里
            ├─────────────┤
            │  第 1 行    │   ← 第一次 rs.next() 后
            ├─────────────┤
            │  第 2 行    │
            ├─────────────┤
            │  (行后)     │   ← rs.next() 返回 false
            └─────────────┘
```

所以：

```java
// ✓ 多行：while
while (rs.next()) { ... }

// ✓ 单行（或只要第一行）：if
if (rs.next()) {
    return rs.getLong(1);
} else {
    return null;            // 没查到，这是正常情况不是异常
}

// ✗ 不调 next() 就取值 → SQLException: Before start of result set
rs.getString("username");
```

`COUNT(*)` 这类聚合查询**一定有一行**（没数据时返回 0），所以可以直接 `rs.next(); return rs.getLong(1);`，但加个 `if` 更稳妥。

### 15.2 列名还是列下标

```java
rs.getString("username");    // 按列名，推荐
rs.getString(2);             // 按下标，从 1 开始
```

| | 列名 | 下标 |
|---|---|---|
| 可读性 | 好 | 差，要数列 |
| 改 SQL 后 | 不受影响 | **列顺序一变就错位，而且不报错** |
| 性能 | 略慢（要查一次映射） | 略快 |

那点性能差距在网络 I/O 面前可以忽略。**一律用列名。** 唯一的例外是 `getGeneratedKeys()`（见 14.2）和聚合结果列（`rs.getLong(1)` 取 `COUNT(*)`）。

用列名时注意：**`SELECT a.id, b.id FROM a JOIN b` 这种重名列，`rs.getLong("id")` 取到的是第一个**。JOIN 查询一定要给重名列起别名：

```sql
SELECT u.id AS user_id, o.id AS order_id FROM users u JOIN orders o ON u.id = o.user_id
```

### 15.3 类型映射对照表

| MySQL 类型 | 推荐 Java 类型 | 怎么取 |
|---|---|---|
| `BIGINT` | `long` / `Long` | `rs.getLong("id")` |
| `INT` | `int` / `Integer` | `rs.getInt("age")` |
| `TINYINT` | `int`，布尔语义用 `boolean` | `rs.getInt` / `rs.getBoolean` |
| `DECIMAL` | **`BigDecimal`** | `rs.getBigDecimal("balance")` |
| `VARCHAR` / `CHAR` / `TEXT` | `String` | `rs.getString("username")` |
| `DATETIME` | **`LocalDateTime`** | `rs.getObject("created_at", LocalDateTime.class)` |
| `DATE` | **`LocalDate`** | `rs.getObject("birthday", LocalDate.class)` |
| `TIME` | **`LocalTime`** | `rs.getObject("open_at", LocalTime.class)` |
| `TIMESTAMP` | `Instant` / `OffsetDateTime` | `rs.getObject("ts", OffsetDateTime.class)` |
| `BOOLEAN`(=`TINYINT(1)`) | `boolean` | `rs.getBoolean("flag")` |
| `BLOB` | `byte[]` | `rs.getBytes("data")` |
| `JSON` | `String`（再用 JSON 库解析） | `rs.getString("ext")` |

**时间类型是重点。** JDBC 4.2（Java 8 时代）起支持 `java.time`，但很多代码还在用旧 API：

```java
// ✗ 老写法：java.sql.Timestamp → java.util.Date，可变、线程不安全、时区行为隐晦
Timestamp ts = rs.getTimestamp("created_at");
Date d = new Date(ts.getTime());

// ✓ 新写法：直接拿 LocalDateTime
LocalDateTime createdAt = rs.getObject("created_at", LocalDateTime.class);
```

写入同理：

```java
ps.setObject(1, LocalDateTime.now());             // ✓
ps.setTimestamp(1, Timestamp.valueOf(ldt));       // 旧写法，能用但没必要
```

**为什么 `DATETIME` 配 `LocalDateTime` 而不是 `Instant`：** `DATETIME` 存的是不带时区的字面值，`LocalDateTime` 也是不带时区的本地时间，语义严格对应 —— 中间没有任何时区转换，也就没有偏 8 小时的机会。而 `Instant` 是时间轴上的一个绝对点，和它之间的转换必须指定时区，这就是坑的来源。

**`DECIMAL` 必须用 `BigDecimal`：**

```java
// ✗ 精度丢失，和第 4.2 节讲的是同一个问题
double balance = rs.getDouble("balance");

// ✓
BigDecimal balance = rs.getBigDecimal("balance");
```

`BigDecimal` 用起来的三个注意点：

```java
// ① 比较大小用 compareTo，不要用 equals
new BigDecimal("1.0").equals(new BigDecimal("1.00"));      // false！标度不同
new BigDecimal("1.0").compareTo(new BigDecimal("1.00"));   // 0，相等

// ② 构造要用字符串，不要用 double
new BigDecimal(0.1);          // 0.1000000000000000055511151231257827...
new BigDecimal("0.1");        // 0.1  ✓
BigDecimal.valueOf(0.1);      // 0.1  ✓（内部走 Double.toString）

// ③ 除法必须指定精度和舍入方式，否则除不尽会抛 ArithmeticException
a.divide(b);                                      // ✗ 可能抛异常
a.divide(b, 2, RoundingMode.HALF_UP);             // ✓
```

### 15.4 NULL 的坑：getInt 返回 0

这是 JDBC 最隐蔽的一个陷阱。基本类型没法表示 `null`，所以 `getInt` 遇到 `NULL` 时返回 **0**，`getLong` 返回 **0**，`getDouble` 返回 **0.0**，`getBoolean` 返回 **false** —— 全都不报错。

```java
// carol 的 age 在数据库里是 NULL
int age = rs.getInt("age");        // 0，分不清是「0 岁」还是「没填」
```

三种正确做法：

```java
// 方法一：getObject + 包装类（推荐，最直接）
Integer age = rs.getObject("age", Integer.class);
if (age == null) { ... }

// 方法二：getInt 后用 wasNull() 确认（wasNull 必须紧跟在取值之后调用）
int age = rs.getInt("age");
if (rs.wasNull()) {
    age = -1;    // 或者走别的分支
}

// 方法三：在 SQL 里就处理掉
// SELECT IFNULL(age, -1) AS age FROM users
```

`wasNull()` 的语义是「**上一次** `getXxx` 读到的值是否为 NULL」，所以顺序不能错：

```java
int age = rs.getInt("age");
String city = rs.getString("city");
if (rs.wasNull()) { ... }          // ✗ 这时判断的是 city 不是 age
```

`getString`、`getBigDecimal`、`getObject` 这些返回引用类型的方法遇到 `NULL` 会正常返回 `null`，不受这个坑影响。所以**能用引用类型就用引用类型**，是最省心的策略。

完整演示：[`demo/jdbc/s15_resultset/NullTrapDemo.java`](demo/jdbc/s15_resultset/NullTrapDemo.java)

```
// 示意输出
用户 carol（age 在库里是 NULL）：
  rs.getInt("age")                      = 0          ← 看不出是 NULL
  rs.wasNull()（紧跟其后）              = true       ← 要靠这个判断
  rs.getObject("age", Integer.class)    = null       ← 一步到位
  rs.getString("age")                   = null
  rs.getBoolean("status")               = true       （status=1）
  rs.getBigDecimal("balance")           = 0.00       ← 这是真的 0，不是 NULL
```

### 15.5 ResultSetMetaData：处理不确定的列

查询结果的列不确定时（比如执行用户输入的 SQL、做数据导出），用元数据遍历：

```java
try (ResultSet rs = ps.executeQuery()) {
    ResultSetMetaData meta = rs.getMetaData();
    int cols = meta.getColumnCount();

    // 打表头
    for (int i = 1; i <= cols; i++) {
        System.out.print(meta.getColumnLabel(i) + "\t");    // 注意是 Label 不是 Name
    }
    System.out.println();

    // 打数据
    while (rs.next()) {
        for (int i = 1; i <= cols; i++) {
            Object v = rs.getObject(i);
            System.out.print((v == null ? "NULL" : v) + "\t");
        }
        System.out.println();
    }
}
```

**`getColumnLabel(i)` 和 `getColumnName(i)` 的区别**：有 `AS` 别名时，`Label` 返回别名，`Name` 返回原始列名。做通用映射时要用 `getColumnLabel` —— 否则 `SELECT COUNT(*) AS total` 拿到的列名会是个表达式而不是 `total`。

第 20 节的迷你 JdbcTemplate 会用到这套 API。

---

## 16. 资源管理：连接泄漏是怎么发生的

### 16.1 必须关，而且关的顺序有讲究

`Connection`、`Statement`、`ResultSet` 都持有数据库端的资源。不关的后果：

```
// 示意输出：一个泄漏连接的程序跑一会儿之后
java.sql.SQLNonTransientConnectionException:
  Data source rejected establishment of connection, message from server:
  "Too many connections"
```

MySQL 的 `max_connections` 默认 151。泄漏 151 次，整个数据库就**对所有应用拒绝服务** —— 不只是你的程序，连 DBA 都可能登不进去。这是 JDBC 里最严重的一类 bug。

### 16.2 try-with-resources 的三层写法

```java
try (Connection conn = dataSource.getConnection();
     PreparedStatement ps = conn.prepareStatement(sql)) {

    ps.setString(1, city);

    try (ResultSet rs = ps.executeQuery()) {     // rs 在 setXxx 之后才能创建，所以单独一层
        while (rs.next()) { ... }
    }
}
```

为什么 `ResultSet` 要单独一层：`executeQuery()` 必须在 `setString()` 之后调用，而同一个 try 的资源声明是一次性写完的，没法在中间插入 `setString`。参数不需要动态设置时可以写成一层：

```java
try (Connection conn = ds.getConnection();
     Statement st = conn.createStatement();
     ResultSet rs = st.executeQuery("SELECT COUNT(*) FROM users")) {
    ...
}
```

**关闭顺序是声明顺序的反序**：`rs` → `ps` → `conn`。这正是需要的顺序 —— 先关子资源再关父资源。这件事 try-with-resources 免费帮你做对了，手写 `finally` 很容易搞错。

### 16.3 手写 finally 的四个错误

对比一下为什么不该手写：

```java
// ✗ 错误一：ps 创建失败时 conn 永远不关
Connection conn = ds.getConnection();
PreparedStatement ps = conn.prepareStatement(sql);   // 这里抛异常 → 下面的 finally 根本没进
try { ... } finally { ps.close(); conn.close(); }

// ✗ 错误二：ps.close() 抛异常，conn.close() 就不执行了
finally {
    ps.close();          // 抛异常
    conn.close();        // 执行不到 → 连接泄漏
}

// ✗ 错误三：没判空，前面某个资源没创建成功就 NPE
finally { rs.close(); ps.close(); conn.close(); }

// ✗ 错误四：嵌套 try-catch 把原始异常吞掉了
finally {
    try { conn.close(); } catch (SQLException e) { }   // 原始业务异常被 close 的异常覆盖
}
```

要全部避免这四个问题，手写的正确版本长这样：

```java
Connection conn = null; PreparedStatement ps = null; ResultSet rs = null;
try {
    conn = ds.getConnection();
    ps = conn.prepareStatement(sql);
    rs = ps.executeQuery();
    ...
} finally {
    if (rs != null)   try { rs.close(); }   catch (SQLException ignore) {}
    if (ps != null)   try { ps.close(); }   catch (SQLException ignore) {}
    if (conn != null) try { conn.close(); } catch (SQLException ignore) {}
}
```

**13 行，而且还把 close 的异常丢了。** try-with-resources 用 3 行做到同样的事，而且 close 时的异常会作为**被抑制异常**（suppressed exception）附在原始异常上，不会丢失信息：

```java
catch (SQLException e) {
    e.printStackTrace();
    for (Throwable s : e.getSuppressed()) {      // close 时的异常在这里
        System.err.println("关闭时还出了错: " + s);
    }
}
```

### 16.4 关 Connection 时子资源会自动关吗

规范上：关 `Connection` 时它创建的 `Statement` 会被关闭，关 `Statement` 时它的 `ResultSet` 会被关闭。所以只关 `Connection` **理论上**够了。

但实践上**仍然要全部显式关闭**，三个原因：

1. **用连接池时 `conn.close()` 不是真的关闭**，而是「归还到池里」。归还前如果 `Statement` 没关，这些资源会一直挂在那条连接上，连接被复用时越积越多，最终 `Can't create more than max_prepared_stmt_count statements`。
2. 循环里创建 `Statement` 而不关，在一次方法调用内就能耗尽资源 —— 连接还没来得及关。
3. 「依赖隐式关闭」让代码意图不清楚，review 时没法判断是漏写还是有意为之。

```java
// ✗ 循环里泄漏 Statement，哪怕最后 conn 关了也已经出事
try (Connection conn = ds.getConnection()) {
    for (int i = 0; i < 10000; i++) {
        PreparedStatement ps = conn.prepareStatement("SELECT ?");   // 1 万个没关的 ps
        ps.setInt(1, i);
        ps.executeQuery();
    }
}

// ✓ 更好的做法：把 PreparedStatement 提到循环外复用
try (Connection conn = ds.getConnection();
     PreparedStatement ps = conn.prepareStatement("SELECT ?")) {
    for (int i = 0; i < 10000; i++) {
        ps.setInt(1, i);
        try (ResultSet rs = ps.executeQuery()) { ... }
    }
}
```

最后这个写法还顺带说明了 `PreparedStatement` 的另一个好处：**同一条 SQL 模板可以反复 `setXxx` + 执行**，不用每次重新 prepare。

### 16.5 怎么发现泄漏

连接泄漏的症状是「跑一段时间后变慢，最后报连不上」，不容易定位。三个手段：

**① 数据库侧看连接数**

```sql
SHOW STATUS LIKE 'Threads_connected';        -- 当前连接数
SHOW PROCESSLIST;                            -- 看每条连接在干什么
SELECT * FROM performance_schema.threads WHERE type = 'FOREGROUND';
```

正常情况下连接数应该稳定在连接池配置的范围内。持续增长就是泄漏。

**② 连接池的泄漏检测（最有效）**

HikariCP 有一个专门的参数：

```java
config.setLeakDetectionThreshold(60_000);    // 连接借出超过 60 秒未归还就打警告栈
```

它会把**借出连接时的调用栈**打出来，直接指到泄漏的那一行代码。生产环境可以常开，开销很小。

**③ 代码评审的检查点**：所有 `getConnection()` 都在 try-with-resources 的资源声明里。出现裸的 `Connection conn = ds.getConnection();` 就要追问。

---

## 17. 事务：Java 端怎么控制

### 17.1 三步模板

JDBC 的连接默认 `autoCommit = true`，每条 SQL 自己就是一个事务。要把多条语句绑在一起，必须关掉它：

```java
Connection conn = ds.getConnection();
conn.setAutoCommit(false);              // ① 开启事务
try {
    // ... 多条 SQL ...
    conn.commit();                      // ② 全部成功 → 提交
} catch (Exception e) {
    conn.rollback();                    // ③ 任何失败 → 回滚
    throw e;
} finally {
    conn.setAutoCommit(true);           // ④ 还原（用连接池时尤其重要）
    conn.close();
}
```

第 ④ 步容易漏但很关键：**用连接池时 `close()` 只是归还连接，`autoCommit=false` 这个状态会留在连接上**。下一个人拿到这条连接后，他的 SQL 执行完不会自动提交 —— 于是出现「代码执行成功了但数据库里没数据」这种极难排查的 bug。

> HikariCP 在归还连接时会按配置重置 `autoCommit`，所以实际没这么危险。但不要依赖连接池的行为，自己还原是正确的习惯。

### 17.2 转账：完整的例子

[`demo/jdbc/s17_tx/TransferDemo.java`](demo/jdbc/s17_tx/TransferDemo.java)

```java
/** 从 fromId 转 amount 给 toId。余额不足或任何一步失败则整体回滚。 */
public static void transfer(DataSource ds, long fromId, long toId, BigDecimal amount)
        throws SQLException {

    String deduct = "UPDATE users SET balance = balance - ? WHERE id = ? AND balance >= ?";
    String add    = "UPDATE users SET balance = balance + ? WHERE id = ?";

    Connection conn = ds.getConnection();
    boolean originalAutoCommit = conn.getAutoCommit();
    try {
        conn.setAutoCommit(false);

        // ① 扣款。把余额判断写进 WHERE，用影响行数判断是否成功（见第 6.4 节）
        try (PreparedStatement ps = conn.prepareStatement(deduct)) {
            ps.setBigDecimal(1, amount);
            ps.setLong(2, fromId);
            ps.setBigDecimal(3, amount);
            if (ps.executeUpdate() == 0) {
                throw new IllegalStateException("余额不足或账户不存在: id=" + fromId);
            }
        }

        // ② 加款
        try (PreparedStatement ps = conn.prepareStatement(add)) {
            ps.setBigDecimal(1, amount);
            ps.setLong(2, toId);
            if (ps.executeUpdate() == 0) {
                throw new IllegalStateException("收款账户不存在: id=" + toId);
            }
        }

        conn.commit();
    } catch (Exception e) {
        conn.rollback();
        throw (e instanceof SQLException se) ? se : new SQLException(e);
    } finally {
        conn.setAutoCommit(originalAutoCommit);
        conn.close();
    }
}
```

```
// 示意输出
=== 转账前 ===
alice(id=1) balance = 1000.00
bob  (id=2) balance = 250.50

=== 转账 200 元：alice → bob ===
提交成功
alice = 800.00
bob   = 450.50

=== 转账 99999 元：alice → bob（余额不足）===
捕获异常: 余额不足或账户不存在: id=1
已回滚
alice = 800.00      ← 没变
bob   = 450.50      ← 没变

=== 转账 100 元给不存在的账户 999 ===
捕获异常: 收款账户不存在: id=999
已回滚
alice = 800.00      ← 扣款那一步虽然执行成功了，但被回滚
```

最后一个场景是事务的价值所在：**扣款已经执行成功、影响了 1 行，但因为后续步骤失败，这个修改被完整撤销了。** 没有事务的话 alice 的 100 块就凭空消失。

### 17.3 Savepoint：部分回滚

```java
conn.setAutoCommit(false);
try {
    insertOrder(conn, "NO_A", 100);        // 这一笔必须成功

    Savepoint sp = conn.setSavepoint("afterA");
    try {
        insertOrder(conn, "NO_B", 200);    // 这一笔可选，失败不影响 A
        sendNotification();                 // 假设这里抛异常
    } catch (Exception e) {
        conn.rollback(sp);                 // 只回到 sp，NO_A 还在
        System.out.println("可选步骤失败，已回滚到保存点，主流程继续");
    }

    conn.commit();
} catch (Exception e) {
    conn.rollback();                       // 不带参数 = 回滚整个事务
    throw e;
}
```

```
// 示意输出
插入 NO_A 成功
插入 NO_B 成功
通知失败: 模拟的网络异常
可选步骤失败，已回滚到保存点，主流程继续
提交完成
数据库里的订单: NO_A          ← NO_B 被回滚了
```

`rollback(sp)` 和 `rollback()` 的区别要分清：**带参数回到保存点、事务还活着；不带参数整个事务结束。**

Savepoint 实际用得不多，因为「一部分必须成功、一部分可以失败」通常意味着应该拆成两个事务。它主要用在批量处理里 —— 一批 1000 条，某条失败只跳过它而不是整批重来。

### 17.4 Java 端设置隔离级别

```java
System.out.println(isolationName(conn.getTransactionIsolation()));   // REPEATABLE_READ

conn.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
```

| 常量 | 对应 SQL |
|---|---|
| `TRANSACTION_READ_UNCOMMITTED` | `READ UNCOMMITTED` |
| `TRANSACTION_READ_COMMITTED` | `READ COMMITTED` |
| `TRANSACTION_REPEATABLE_READ` | `REPEATABLE READ`（MySQL 默认） |
| `TRANSACTION_SERIALIZABLE` | `SERIALIZABLE` |

**必须在 `setAutoCommit(false)` 之后、第一条 SQL 之前设置**，事务已经开始了再改不生效。

用两个连接可以在 Java 里复现第 10.9 节的实验：

[`demo/jdbc/s17_tx/IsolationDemo.java`](demo/jdbc/s17_tx/IsolationDemo.java)

```java
try (Connection a = ds.getConnection(); Connection b = ds.getConnection()) {
    a.setAutoCommit(false);
    a.setTransactionIsolation(level);          // 实验的隔离级别

    BigDecimal first = readBalance(a, 1L);     // A 第一次读

    b.setAutoCommit(false);                    // B 改并提交
    updateBalance(b, 1L, first.add(BigDecimal.valueOf(500)));
    b.commit();

    BigDecimal second = readBalance(a, 1L);    // A 第二次读
    a.commit();

    System.out.printf("%s: 第一次=%s 第二次=%s → %s%n",
        isolationName(level), first, second,
        first.compareTo(second) == 0 ? "可重复读 ✓" : "不可重复读 ✗");
}
```

```
// 示意输出
READ_COMMITTED  : 第一次=1000.00 第二次=1500.00 → 不可重复读 ✗
REPEATABLE_READ : 第一次=1500.00 第二次=1500.00 → 可重复读 ✓
```

### 17.5 四个常见错误

**① `catch` 里没 `rollback`**

```java
// ✗ 异常被打印了，但事务既没提交也没回滚
try { ... conn.commit(); }
catch (SQLException e) { e.printStackTrace(); }
```

这条连接会一直持有行锁，直到连接超时或被归还（归还时连接池会回滚）。期间所有访问同一行的请求全部阻塞。**`catch` 里必须 `rollback`。**

**② 事务里做耗时操作**

```java
// ✗ 持锁期间发 HTTP 请求，对方慢 3 秒，锁就持有 3 秒
conn.setAutoCommit(false);
updateOrder(conn, orderId);
httpClient.send(notifyRequest);       // ← 挪到 commit 之后去
conn.commit();
```

事务应该只包含数据库操作。发消息、调接口、写文件都放到事务提交之后。

**③ 多个连接以为在同一个事务里**

```java
// ✗ 两条不同的连接 = 两个独立事务，第一个的修改已经提交了，回滚不了
try (Connection c1 = ds.getConnection()) { c1.setAutoCommit(false); deduct(c1); c1.commit(); }
try (Connection c2 = ds.getConnection()) { c2.setAutoCommit(false); add(c2);    c2.commit(); }
```

**事务的边界就是 `Connection`。** 要在一个事务里的操作，必须共用同一个 `Connection` 对象 —— 这也是为什么 DAO 方法常常要接受一个 `Connection` 参数（第 20 节），或者用 Spring 的 `TransactionSynchronizationManager` 把连接绑在线程上。

**④ 以为 `SELECT` 不需要事务**

单条 `SELECT` 确实不需要。但**同一个逻辑里的多条 `SELECT` 需要**，否则中间可能被别人改掉：

```java
// 对账场景：两次查询之间别人转了钱，总额就对不上
conn.setAutoCommit(false);
BigDecimal a = readBalance(conn, 1L);
BigDecimal b = readBalance(conn, 2L);
conn.commit();                        // RR 级别下，这两次读看到的是同一个快照
```

---

## 18. 批处理：一万条插入的四种写法

### 18.1 四种写法

[`demo/jdbc/s18_batch/BatchPerf.java`](demo/jdbc/s18_batch/BatchPerf.java)

**写法一：逐条执行（最慢）**

```java
try (PreparedStatement ps = conn.prepareStatement(
        "INSERT INTO orders (order_no, user_id, amount) VALUES (?,?,?)")) {
    for (int i = 0; i < 10000; i++) {
        ps.setString(1, "BATCH_" + i);
        ps.setLong(2, 1L);
        ps.setBigDecimal(3, new BigDecimal("9.90"));
        ps.executeUpdate();          // 1 万次网络往返 + 1 万次自动提交
    }
}
```

慢在两处：**1 万次网络往返**，加上 `autoCommit=true` 导致的 **1 万次事务提交**（每次提交都要把 redo log 刷盘）。

**写法二：逐条执行 + 单个事务**

```java
conn.setAutoCommit(false);
try (PreparedStatement ps = conn.prepareStatement(sql)) {
    for (int i = 0; i < 10000; i++) { ...; ps.executeUpdate(); }
}
conn.commit();                        // 只提交一次
```

省掉了 9999 次刷盘，但网络往返还是 1 万次。

**写法三：addBatch（但没开 rewriteBatchedStatements）**

```java
conn.setAutoCommit(false);
try (PreparedStatement ps = conn.prepareStatement(sql)) {
    for (int i = 0; i < 10000; i++) {
        ps.setString(1, "BATCH_" + i);
        ps.setLong(2, 1L);
        ps.setBigDecimal(3, new BigDecimal("9.90"));
        ps.addBatch();                       // 攒着
        if (i % 500 == 499) {
            ps.executeBatch();               // 每 500 条发一次
            ps.clearBatch();
        }
    }
    ps.executeBatch();                       // 别忘了最后不足 500 的那一批
}
conn.commit();
```

**不开 `rewriteBatchedStatements=true` 的话，这一步几乎没有提速** —— Connector/J 只是把语句攒在客户端，最后仍然一条一条发给服务器。这是批处理最大的认知陷阱：代码写对了但参数没开，以为批处理没用。

**写法四：addBatch + rewriteBatchedStatements=true（推荐）**

代码和写法三**完全一样**，只是 URL 上加参数：

```
jdbc:mysql://...?rewriteBatchedStatements=true
```

驱动会把 500 条 `INSERT` 改写成一条多值 SQL：

```sql
INSERT INTO orders (order_no,user_id,amount) VALUES ('BATCH_0',1,9.90),('BATCH_1',1,9.90),...
```

**500 次网络往返变成 1 次**，这才是批处理真正的加速来源。

### 18.2 耗时对比

```
// 示意输出：插入 10000 行 orders
// 耗时只用于比较量级，绝对值和机器、磁盘、网络都有关，每次运行都不同
+--------------------------------------------------+----------+--------+
| 写法                                             | 耗时     | 倍数   |
+--------------------------------------------------+----------+--------+
| ① 逐条 executeUpdate + autoCommit                | 28500 ms | 1x     |
| ② 逐条 executeUpdate + 单事务                    |  4200 ms | 7x     |
| ③ addBatch（rewriteBatchedStatements=false）     |  3900 ms | 7x     |
| ④ addBatch（rewriteBatchedStatements=true）      |   380 ms | 75x    |
| ⑤ 手拼多值 INSERT（500 行一条）                  |   340 ms | 84x    |
+--------------------------------------------------+----------+--------+
```

两个结论：

1. **③ 和 ② 差不多** —— 没开改写参数的 `addBatch` 白写了。
2. **④ 和 ⑤ 几乎一样快**，但 ④ 是标准 JDBC API、能防注入、代码干净。**所以不要自己拼多值 SQL**，用 `addBatch` + 参数就行。

### 18.3 五个注意点

**① 分批提交，不要一次攒 10 万条**

```java
if (i % 500 == 499) { ps.executeBatch(); ps.clearBatch(); }
```

一次性攒太多，客户端内存吃不住，而且会超过 MySQL 的 `max_allowed_packet`（默认 64 MB）限制，报 `Packet for query is too large`。**每批 500～1000 条是常用区间。**

**② 循环结束后要再 `executeBatch()` 一次**，否则最后不满一批的数据丢了。这是批处理最常见的 bug。

**③ `executeBatch()` 返回每条语句的影响行数数组**

```java
int[] counts = ps.executeBatch();
```

数组元素可能是：影响行数、`Statement.SUCCESS_NO_INFO`（-2，成功但不知道行数）、`Statement.EXECUTE_FAILED`（-3）。**开了 `rewriteBatchedStatements=true` 后，返回的常常是 -2** —— 因为多条语句被合并成一条，驱动没法分辨各自影响了几行。所以**不要依赖批处理的返回值做业务判断**。

**④ 中途失败的行为要想清楚**

某一条违反唯一键时，MySQL 的行为是：驱动抛 `BatchUpdateException`，**已经执行的部分可能已经生效**。所以批处理一定要配事务：

```java
conn.setAutoCommit(false);
try {
    ...executeBatch()...
    conn.commit();
} catch (BatchUpdateException e) {
    conn.rollback();
    int[] counts = e.getUpdateCounts();    // 能看出失败在第几条
    throw e;
}
```

要「失败的跳过、成功的保留」，用 `INSERT IGNORE` 或 `ON DUPLICATE KEY UPDATE`（第 6.2 节），不要靠 catch 异常。

**⑤ `UPDATE` / `DELETE` 也能批处理，但改写不生效**

`rewriteBatchedStatements` 只能把 `INSERT` 合并成多值形式。批量 `UPDATE` 时驱动会把多条语句用分号拼起来一次发送（需要 `allowMultiQueries=true`），提速有限。大批量更新的更优做法是：

```sql
-- 用 CASE WHEN 一条 SQL 更新多行
UPDATE orders SET status = CASE id
    WHEN 1 THEN 'PAID' WHEN 2 THEN 'CANCELLED' WHEN 3 THEN 'PAID'
END WHERE id IN (1,2,3);
```

---

## 19. 连接池：为什么不能每次 new

### 19.1 一条连接的成本

第 12.4 节测到建连接要 **143 ms**。这个时间花在：

```
① TCP 三次握手                        ~1 ms（本机）/ ~10 ms（跨机房）
② MySQL 服务端 fork 线程、分配缓冲区    ~10 ms
③ 认证握手（caching_sha2_password）    ~100 ms（首次要 RSA 公钥交换）
④ 设置会话变量（字符集、时区、隔离级别）  ~5 ms
```

对比一下：一次简单的 `SELECT ... WHERE id = ?` 查询只要 **1～2 ms**。

**也就是说，每次新建连接的开销是查询本身的几十到上百倍。** 一个 QPS 500 的接口，如果每个请求都新建连接，光建连接就要 500 × 0.143 = 71 秒的 CPU 时间每秒 —— 根本跑不动。

```
// 示意输出（demo/jdbc/s19_pool/PoolVsNewPerf.java，各执行 200 次简单查询）
每次 DriverManager.getConnection()     : 21400 ms  (平均 107.0 ms/次)
从 HikariCP 池里 getConnection()       :   260 ms  (平均   1.3 ms/次)
                                         → 快约 82 倍
```

连接池做的事很简单：**启动时建好 N 条连接放着，用完归还而不是关闭。** `getConnection()` 从「建立一条新连接」变成「从队列里取一个现成的」，开销从百毫秒级降到微秒级。

### 19.2 HikariCP 最小配置

HikariCP 是目前的事实标准（Spring Boot 2.0 起的默认连接池）。最新版 **7.1.0**，要求 JDK 11+，另需一个 `slf4j-api` jar（否则启动时打警告，功能不受影响）。

```bash
cd demo/jdbc/lib
curl -O https://repo1.maven.org/maven2/com/zaxxer/HikariCP/7.1.0/HikariCP-7.1.0.jar
curl -O https://repo1.maven.org/maven2/org/slf4j/slf4j-api/2.0.17/slf4j-api-2.0.17.jar
```

```java
public final class DataSourceProvider {
    private static final HikariDataSource DS;

    static {
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl(DbConfig.url());
        config.setUsername(DbConfig.username());
        config.setPassword(DbConfig.password());

        // --- 池大小 ---
        config.setMaximumPoolSize(10);           // 最大连接数
        config.setMinimumIdle(2);                // 最小空闲连接

        // --- 超时（毫秒）---
        config.setConnectionTimeout(3_000);      // 等不到连接就抛异常，别无限等
        config.setIdleTimeout(600_000);          // 空闲 10 分钟回收
        config.setMaxLifetime(1_740_000);        // 连接最长存活 29 分钟

        // --- 排障 ---
        config.setLeakDetectionThreshold(60_000);  // 借出超 60 秒未归还 → 打栈
        config.setPoolName("demo-pool");

        // --- 把预编译缓存打开（这几个参数 HikariCP 官方明确推荐）---
        config.addDataSourceProperty("cachePrepStmts", "true");
        config.addDataSourceProperty("prepStmtCacheSize", "250");
        config.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        config.addDataSourceProperty("useServerPrepStmts", "true");

        DS = new HikariDataSource(config);
        Runtime.getRuntime().addShutdownHook(new Thread(DS::close));
    }

    public static DataSource get() { return DS; }

    private DataSourceProvider() {}
}
```

用法和 `DriverManager` 唯一的区别是换个地方拿连接：

```java
try (Connection conn = DataSourceProvider.get().getConnection()) {
    ...
}   // close() = 归还到池里，不是真的关闭
```

**`conn.close()` 在连接池下的语义是「归还」。** 所以照样要写（不写就是泄漏），但它很快，而且不会真的断开 TCP。

### 19.3 maximumPoolSize 该设多少

直觉是「越大越好」，**这是错的**。连接数超过数据库的处理能力后，增加连接只会增加上下文切换和锁竞争，吞吐反而下降。

一个被广泛引用的起点公式是 `连接数 = CPU 核数 × 2 + 有效磁盘数`，用在 **数据库服务器**的核数上。一台 8 核、单块 SSD 的数据库，大约 `8×2+1 = 17`。

实践上的几条经验：

| 场景 | 建议 |
|---|---|
| 单个应用实例 | **10 左右起步**，压测后调整 |
| 多个实例共享一个库 | 所有实例的 `maximumPoolSize` 之和要**明显小于** MySQL 的 `max_connections`（默认 151） |
| 发现连接不够用 | 先查**慢 SQL** —— 十有八九是某条查询持有连接太久，而不是池子太小 |
| `minimumIdle` | 设成 `maximumPoolSize` 的 1/5 ～ 1/2，或者干脆等于 max（避免突发流量时现场建连接） |

**「等不到连接就抛异常」比「无限等待」好。** `connectionTimeout` 一定要设（默认 30 秒太长），超时快速失败能避免请求线程全部堆在这里，把问题从「数据库慢」恶化成「整个应用无响应」。

### 19.4 maxLifetime 和 MySQL 的 wait_timeout

这是连接池配置里最容易忽略、又最容易引发线上诡异报错的一项。

MySQL 服务端有个 `wait_timeout`（默认 **28800 秒 = 8 小时**），连接空闲超过这个时间，**服务端会单方面断开**。而连接池不知道这件事，仍然把这条连接当好的借出去，于是业务代码拿到一条死连接：

```
// 示意输出
com.mysql.cj.jdbc.exceptions.CommunicationsException: Communications link failure
  The last packet successfully received from the server was 28,801,000 milliseconds ago.
```

解决办法：**让连接池主动在服务端超时之前把连接换掉**。

```sql
SHOW VARIABLES LIKE 'wait_timeout';        -- 先查服务端的值
```

```java
// 规则：maxLifetime 要比 wait_timeout 小，官方建议至少小 30 秒
config.setMaxLifetime(1_740_000);     // 29 分钟
```

为什么用 29 分钟而不是接近 8 小时：云厂商的 RDS、以及中间的负载均衡器/防火墙，往往有更短的空闲连接回收时间（常见 5～30 分钟），比 MySQL 自己的 `wait_timeout` 先动手。设成 29 分钟是个在各种环境下都比较安全的值。

另外两道保险：

```java
config.setKeepaliveTime(120_000);               // 每 2 分钟 ping 一次空闲连接
config.setConnectionTestQuery("SELECT 1");      // 老驱动才需要；MySQL 驱动支持 isValid()，不用设
```

### 19.5 其他连接池

| 连接池 | 特点 |
|---|---|
| **HikariCP** | 最快，代码量极小，Spring Boot 默认。**新项目首选** |
| **Druid** | 阿里出品，**内置 SQL 监控页面、慢 SQL 统计、防火墙**。功能多，国内用得广 |
| **DBCP2** / **C3P0** | 老项目遗留，性能明显落后，不要用在新项目 |

HikariCP 和 Druid 的选择：只要连接池就用 HikariCP；需要开箱即用的 SQL 监控面板就用 Druid。

---

## 20. 工程化：手写一个迷你 JdbcTemplate

### 20.1 裸 JDBC 的问题

把前面学的东西拼起来写一个查询，长这样：

```java
public List<User> findByCity(String city) throws SQLException {
    List<User> list = new ArrayList<>();
    String sql = "SELECT id, username, nickname, age, balance, city, status, created_at "
               + "FROM users WHERE city = ? ORDER BY id";
    try (Connection conn = DataSourceProvider.get().getConnection();
         PreparedStatement ps = conn.prepareStatement(sql)) {
        ps.setString(1, city);
        try (ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                User u = new User();
                u.setId(rs.getLong("id"));
                u.setUsername(rs.getString("username"));
                u.setNickname(rs.getString("nickname"));
                u.setAge(rs.getObject("age", Integer.class));
                u.setBalance(rs.getBigDecimal("balance"));
                u.setCity(rs.getString("city"));
                u.setStatus(rs.getInt("status"));
                u.setCreatedAt(rs.getObject("created_at", LocalDateTime.class));
                list.add(u);
            }
        }
    }
    return list;
}
```

**真正的业务逻辑只有「按城市查用户」这一句话，其余 20 行全是模板代码。** 再写 `findById`、`findAll`、`findByStatus`，这 20 行要复制 4 遍。

要消掉的是两类重复：**资源管理**（每个方法都一样）和**行映射**（每个方法里把 `ResultSet` 转成对象的那段）。

### 20.2 RowMapper：把行映射抽出来

```java
@FunctionalInterface
public interface RowMapper<T> {
    /** 把当前行转成一个对象。实现里不要调用 rs.next()。 */
    T map(ResultSet rs) throws SQLException;
}
```

于是 `User` 的映射规则写一次就够：

```java
public record User(
        Long id, String username, String nickname, Integer age,
        BigDecimal balance, String city, Integer status, LocalDateTime createdAt) {

    /** 复用的列清单，保证 SQL 和映射一致 */
    public static final String COLUMNS =
        "id, username, nickname, age, balance, city, status, created_at";

    public static final RowMapper<User> MAPPER = rs -> new User(
        rs.getObject("id", Long.class),
        rs.getString("username"),
        rs.getString("nickname"),
        rs.getObject("age", Integer.class),          // 用包装类，NULL 安全（见 15.4）
        rs.getBigDecimal("balance"),
        rs.getString("city"),
        rs.getObject("status", Integer.class),
        rs.getObject("created_at", LocalDateTime.class)
    );
}
```

用 `record` 而不是传统 JavaBean：不可变、`equals`/`hashCode`/`toString` 全自动，查询结果本来就不该被改。

### 20.3 DbUtil：把资源管理抽出来

[`demo/jdbc/s20_dao/DbUtil.java`](demo/jdbc/s20_dao/DbUtil.java)

```java
public final class DbUtil {

    private static DataSource ds() { return DataSourceProvider.get(); }

    /** 查多行 */
    public static <T> List<T> queryList(String sql, RowMapper<T> mapper, Object... params) {
        try (Connection conn = ds().getConnection()) {
            return queryList(conn, sql, mapper, params);
        } catch (SQLException e) {
            throw new DataAccessException(sql, e);
        }
    }

    /** 查多行（用调用方给的连接 → 可以参与外部事务） */
    public static <T> List<T> queryList(Connection conn, String sql,
                                        RowMapper<T> mapper, Object... params) {
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            try (ResultSet rs = ps.executeQuery()) {
                List<T> list = new ArrayList<>();
                while (rs.next()) {
                    list.add(mapper.map(rs));
                }
                return list;
            }
        } catch (SQLException e) {
            throw new DataAccessException(sql, e);
        }
    }

    /** 查单行，没有返回 Optional.empty()，查到多行抛异常 */
    public static <T> Optional<T> queryOne(String sql, RowMapper<T> mapper, Object... params) {
        List<T> list = queryList(sql, mapper, params);
        if (list.size() > 1) {
            throw new DataAccessException("期望最多 1 行，实际 " + list.size() + " 行: " + sql, null);
        }
        // 用 ofNullable 而不是 of —— 聚合查询可能返回一行但值是 NULL
        return list.isEmpty() ? Optional.empty() : Optional.ofNullable(list.get(0));
    }

    /** 查单个值：COUNT / SUM / MAX 这类 */
    public static <T> T queryScalar(String sql, Class<T> type, Object... params) {
        List<T> list = queryList(sql, rs -> rs.getObject(1, type), params);
        if (list.isEmpty()) {
            throw new DataAccessException("聚合查询没有返回行: " + sql, null);
        }
        return list.get(0);
    }

    /** INSERT / UPDATE / DELETE，返回影响行数 */
    public static int update(String sql, Object... params) {
        try (Connection conn = ds().getConnection()) {
            return update(conn, sql, params);
        } catch (SQLException e) {
            throw new DataAccessException(sql, e);
        }
    }

    public static int update(Connection conn, String sql, Object... params) {
        requireWhereForDangerousStatements(sql);
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            bind(ps, params);
            return ps.executeUpdate();
        } catch (SQLException e) {
            throw new DataAccessException(sql, e);
        }
    }

    /** INSERT 并返回自增主键 */
    public static long insertReturningKey(Connection conn, String sql, Object... params) {
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(ps, params);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    return keys.getLong(1);
                }
                throw new DataAccessException("没有返回自增主键: " + sql, null);
            }
        } catch (SQLException e) {
            throw new DataAccessException(sql, e);
        }
    }

    /** 事务模板：业务代码只写 lambda，提交回滚和还原状态都由这里负责 */
    public static <T> T inTransaction(TxCallback<T> work) {
        Connection conn = null;
        boolean original = true;
        try {
            conn = ds().getConnection();
            original = conn.getAutoCommit();
            conn.setAutoCommit(false);

            T result = work.doInTransaction(conn);

            conn.commit();
            return result;
        } catch (Exception e) {
            if (conn != null) {
                try { conn.rollback(); }
                catch (SQLException re) { e.addSuppressed(re); }
            }
            throw (e instanceof DataAccessException dae)
                    ? dae : new DataAccessException("事务执行失败", e);
        } finally {
            if (conn != null) {
                try { conn.setAutoCommit(original); conn.close(); }
                catch (SQLException ignore) { /* 归还失败只能记日志 */ }
            }
        }
    }

    @FunctionalInterface
    public interface TxCallback<T> {
        T doInTransaction(Connection conn) throws Exception;
    }

    /** 统一绑定参数：这里集中处理 null 和 java.time */
    private static void bind(PreparedStatement ps, Object... params) throws SQLException {
        if (params == null) return;
        for (int i = 0; i < params.length; i++) {
            ps.setObject(i + 1, params[i]);       // 下标从 1 开始（见 13.5）
        }
    }

    /** 粗粒度防护：不带 WHERE 的 UPDATE / DELETE 直接拒绝 */
    private static void requireWhereForDangerousStatements(String sql) {
        String s = sql.trim().toLowerCase().replaceAll("\\s+", " ");
        boolean dangerous = s.startsWith("update ") || s.startsWith("delete ");
        if (dangerous && !s.contains(" where ")) {
            throw new DataAccessException("拒绝执行不带 WHERE 的全表操作: " + sql, null);
        }
    }

    private DbUtil() {}
}
```

```java
/** 把 SQLException 这个受检异常包成运行时异常，并且带上出错的 SQL */
public class DataAccessException extends RuntimeException {
    public DataAccessException(String message, Throwable cause) {
        super(message, cause);
    }
}
```

几个设计决定值得说明：

| 决定 | 理由 |
|---|---|
| 把 `SQLException` 包成 `RuntimeException` | `SQLException` 是受检异常，每一层都要 `throws` 或 `try`，污染整个调用链。而数据库异常绝大多数是不可恢复的，catch 了也只能往上抛。Spring 的 `DataAccessException` 就是这么做的 |
| 异常消息里带上 SQL | 排查时最想知道的就是哪条 SQL 出错 |
| 每个方法提供「带 `Connection`」和「不带」两个版本 | 不带的自己管连接（单条语句够用）；带的参与调用方的事务（见 17.5 的错误③） |
| `queryOne` 返回 `Optional` | 「查不到」是正常业务分支，不该用 `null` 也不该抛异常 |
| `inTransaction` 用回调 | 把 `commit`/`rollback`/`setAutoCommit` 还原这套模板彻底收口，业务代码不可能写漏 |

### 20.4 UserDao：业务代码变成一行

[`demo/jdbc/s20_dao/UserDao.java`](demo/jdbc/s20_dao/UserDao.java)

```java
public class UserDao {

    private static final String SELECT = "SELECT " + User.COLUMNS + " FROM users ";

    // ---------- 查 ----------

    public Optional<User> findById(long id) {
        return DbUtil.queryOne(SELECT + "WHERE id = ?", User.MAPPER, id);
    }

    public Optional<User> findByUsername(String username) {
        return DbUtil.queryOne(SELECT + "WHERE username = ?", User.MAPPER, username);
    }

    public List<User> findByCity(String city) {
        return DbUtil.queryList(SELECT + "WHERE city = ? ORDER BY id", User.MAPPER, city);
    }

    /** 分页。注意 ORDER BY 带了唯一列 id 兜底（见 7.3） */
    public List<User> findPage(int page, int size) {
        return DbUtil.queryList(SELECT + "ORDER BY created_at DESC, id DESC LIMIT ? OFFSET ?",
                User.MAPPER, size, (page - 1) * size);
    }

    public long count() {
        return DbUtil.queryScalar("SELECT COUNT(*) FROM users", Long.class);
    }

    /** IN 查询：动态生成占位符（见 13.5 ④） */
    public List<User> findByIds(List<Long> ids) {
        if (ids.isEmpty()) return List.of();
        String placeholders = String.join(",", Collections.nCopies(ids.size(), "?"));
        return DbUtil.queryList(SELECT + "WHERE id IN (" + placeholders + ") ORDER BY id",
                User.MAPPER, ids.toArray());
    }

    // ---------- 增删改 ----------

    public long insert(Connection conn, User u) {
        return DbUtil.insertReturningKey(conn,
                "INSERT INTO users (username, password, nickname, age, balance, city, status) "
              + "VALUES (?,?,?,?,?,?,?)",
                u.username(), "hash_placeholder", u.nickname(),
                u.age(), u.balance(), u.city(), u.status());
    }

    public int updateProfile(long id, String nickname, String city) {
        return DbUtil.update("UPDATE users SET nickname = ?, city = ? WHERE id = ?",
                nickname, city, id);
    }

    public int deleteById(long id) {
        return DbUtil.update("DELETE FROM users WHERE id = ?", id);
    }

    // ---------- 事务 ----------

    /** 转账。整个方法体就是第 17.2 节那段逻辑，但模板代码没了 */
    public void transfer(long fromId, long toId, BigDecimal amount) {
        DbUtil.inTransaction(conn -> {
            int deducted = DbUtil.update(conn,
                "UPDATE users SET balance = balance - ? WHERE id = ? AND balance >= ?",
                amount, fromId, amount);
            if (deducted == 0) {
                throw new IllegalStateException("余额不足或账户不存在: id=" + fromId);
            }

            int added = DbUtil.update(conn,
                "UPDATE users SET balance = balance + ? WHERE id = ?", amount, toId);
            if (added == 0) {
                throw new IllegalStateException("收款账户不存在: id=" + toId);
            }
            return null;
        });
    }
}
```

**对比第 20.1 节那个 20 行的 `findByCity`，现在是 1 行。** 而且资源管理、事务、异常包装的逻辑只存在于 `DbUtil` 一个地方，不会出现「某个方法忘了关连接」。

### 20.5 跑一遍

[`demo/jdbc/s20_dao/DaoDemo.java`](demo/jdbc/s20_dao/DaoDemo.java)

```
// 示意输出
=== 1. 基础查询 ===
count()              = 7
findById(1)          = User[id=1, username=alice, nickname=爱丽丝, age=28, balance=1000.00, city=北京, status=1, createdAt=2026-11-01T09:00]
findByUsername(bob)  = Optional[User[id=2, username=bob, ...]]
findById(999)        = Optional.empty          ← 查不到是 Optional 不是 null
findByCity(北京)     = [alice, carol, frank]
findByIds([1,3,5])   = [alice, carol, erin]

=== 2. NULL 安全 ===
carol.age()          = null                    ← 不是 0（见 15.4）

=== 3. 分页 ===
findPage(1, 3)       = [grace, frank, erin]    ← created_at DESC
findPage(2, 3)       = [dave, carol, bob]
findPage(3, 3)       = [alice]

=== 4. 插入 ===
insert(henry)        = 新 id 8
count()              = 8

=== 5. 更新 ===
updateProfile(8, '小亨利', '成都')  = 1 行
findById(8).nickname = 小亨利

=== 6. 事务：转账成功 ===
转账前 alice=1000.00  bob=250.50
transfer(1, 2, 200)
转账后 alice=800.00   bob=450.50

=== 7. 事务：余额不足自动回滚 ===
transfer(1, 2, 99999) → DataAccessException: 事务执行失败
  cause: IllegalStateException: 余额不足或账户不存在: id=1
回滚后 alice=800.00   bob=450.50     ← 两边都没变

=== 8. 安全防护 ===
DbUtil.update("DELETE FROM users") → DataAccessException: 拒绝执行不带 WHERE 的全表操作

=== 9. 清理 ===
deleteById(8)        = 1 行
count()              = 7
```

### 20.6 到此为止，再往前就该用框架了

这个 300 行的 `DbUtil` 已经解决了裸 JDBC 的主要痛点。但继续往下做，你会依次需要：

- 对象到表的自动映射（不想手写 `RowMapper`）
- 动态 SQL（条件有的传有的不传，`WHERE` 要动态拼）
- 一级/二级缓存
- 声明式事务（`@Transactional` 而不是 `inTransaction(...)`）
- 关联对象的加载（查用户时带出他的订单列表）

**这些就是 MyBatis 和 JPA 存在的理由。** 自己继续造，等于重新实现一个 ORM。所以这个迷你版的价值不在于「可以替代框架」，而在于**理解框架在帮你做什么** —— 用过 MyBatis 之后回头看这 300 行，就知道它的 `SqlSession` 是什么、`ResultMap` 是什么、`@Transactional` 到底在哪一层生效。

---

# 收尾

## 21. 常见坑清单

### 坑 1：时间差 8 小时

**症状**：Java 里存 `2026-12-03 10:00`，数据库里是 `2026-12-03 02:00`（或者反过来）。

**原因**：时区在**三个地方**各有一份，任意两个不一致就会偏。

```
① MySQL 服务端时区      SELECT @@time_zone;              → 比如 UTC
② JDBC 连接时区          URL 的 connectionTimeZone        → 没设 = 跟 JVM
③ JVM 时区               TimeZone.getDefault()            → 比如 Asia/Shanghai
```

**彻底解决要三件事同时做对：**

```ini
# ① 服务端（my.cnf）
[mysqld]
default-time-zone = '+08:00'
```

```
# ② 连接 URL
connectionTimeZone=Asia/Shanghai
```

```java
// ③ 业务时间字段用 DATETIME + LocalDateTime，绕开时区转换（见 15.3）
LocalDateTime createdAt = rs.getObject("created_at", LocalDateTime.class);
```

第 ③ 条是关键：`DATETIME` 存字面值、`LocalDateTime` 不带时区，**两者之间没有任何时区换算，也就没有偏移的机会**。真正会被时区影响的是 `TIMESTAMP` 和 `Instant`/`java.util.Date`。

**排查命令**（三个值一起打出来对比）：

```java
System.out.println("JVM 时区    : " + ZoneId.systemDefault());
try (Statement st = conn.createStatement();
     ResultSet rs = st.executeQuery("SELECT @@time_zone, @@system_time_zone, NOW()")) {
    rs.next();
    System.out.println("MySQL time_zone: " + rs.getString(1));
    System.out.println("MySQL 系统时区 : " + rs.getString(2));
    System.out.println("MySQL NOW()    : " + rs.getString(3));
}
System.out.println("Java  now()    : " + LocalDateTime.now());
```

### 坑 2：中文乱码

**症状**：数据库里是 `???` 或 `ä½ å¥½`。

乱码的位置决定了原因：

| 乱码出现在 | 原因 | 修 |
|---|---|---|
| 库里存的就是乱码 | 建表字符集不是 `utf8mb4`，或连接编码不对 | 2.3 节 + URL 加 `characterEncoding=UTF-8` |
| 库里正常，Java 读出来乱 | JVM 默认编码不对（旧 JDK） | JDK 18+ 默认已是 UTF-8；老版本加 `-Dfile.encoding=UTF-8` |
| 控制台乱但数据正常 | 终端编码 | macOS Terminal 默认 UTF-8，一般不是这个问题 |
| emoji 存不进去 | 字符集是 `utf8`(=`utf8mb3`) 而不是 `utf8mb4` | 见 2.3 节 |

```sql
-- 诊断：逐层看字符集
SHOW VARIABLES LIKE 'character_set%';
SHOW CREATE DATABASE java_basics;
SHOW FULL COLUMNS FROM users;          -- 看每一列的 Collation
```

注意：**改表字符集不会改已经存坏的数据**。`ALTER TABLE ... CONVERT TO CHARACTER SET utf8mb4` 只对之后写入的数据有效，已经乱掉的要重新导入。

### 坑 3：Too many connections

**症状**：`Data source rejected establishment of connection ... Too many connections`

```sql
SHOW VARIABLES LIKE 'max_connections';       -- 默认 151
SHOW STATUS LIKE 'Threads_connected';        -- 当前已用
SHOW PROCESSLIST;                            -- 谁占着
```

| 原因 | 怎么确认 | 修 |
|---|---|---|
| 连接泄漏 | 连接数只增不减；开 `leakDetectionThreshold` 看栈 | 补 try-with-resources（第 16 节） |
| 池子配太大 | 实例数 × `maximumPoolSize` > `max_connections` | 调小池子（19.3） |
| 慢 SQL 占着连接 | `SHOW PROCESSLIST` 里有 `Time` 很大的查询 | 优化 SQL / 加索引（10.5） |
| 真的不够 | 以上都排除了 | 调大 `max_connections` |

**顺序很重要：先查泄漏和慢 SQL，最后才考虑调大 `max_connections`。** 盲目调大只是把问题推后，而且连接数过多本身会让 MySQL 变慢（19.3）。

### 坑 4：SQLException 怎么看

```java
catch (SQLException e) {
    System.out.println("message   : " + e.getMessage());
    System.out.println("errorCode : " + e.getErrorCode());    // MySQL 的错误号
    System.out.println("sqlState  : " + e.getSQLState());      // 标准 5 位状态码
}
```

**`errorCode` 是厂商特定的，`SQLState` 是跨数据库标准的。** 要写可移植的判断逻辑用 `SQLState`，要精确识别 MySQL 的具体错误用 `errorCode`。

常见组合：

| errorCode | SQLState | 含义 | 该怎么处理 |
|---|---|---|---|
| 1062 | 23000 | 唯一键冲突 `Duplicate entry` | **业务异常**，转成「用户名已存在」之类的提示 |
| 1452 | 23000 | 外键约束失败 | 业务异常 |
| 1048 | 23000 | 字段不能为 NULL | 代码 bug，修代码 |
| 1406 | 22001 | 数据太长 `Data too long` | 代码 bug 或字段设计太小 |
| 1213 | **40001** | **死锁** | **重试**（见下） |
| 1205 | 40001 | 锁等待超时 | 重试 |
| 1146 | 42S02 | 表不存在 | 环境问题 |
| 1054 | 42S22 | 列不存在 | SQL 写错了 |
| 1045 | 28000 | 认证失败 | 配置问题 |

**唯一键冲突应该当业务分支处理，不要让它变成 500 错误：**

```java
try {
    userDao.insert(conn, user);
} catch (DataAccessException e) {
    if (e.getCause() instanceof SQLIntegrityConstraintViolationException se
            && se.getErrorCode() == 1062) {
        throw new BusinessException("用户名已被占用: " + user.username());
    }
    throw e;
}
```

> 注意：「先 `SELECT` 查有没有，没有再 `INSERT`」在并发下挡不住重复 —— 两个请求可能同时查到「没有」。**唯一索引才是真正的保证**，catch 1062 是配套的处理方式。

### 坑 5：死锁要重试

`SQLState = "40001"` 表示「事务因为并发冲突被回滚，重试可能成功」。这是**正常的并发现象，不是 bug**。

```java
public static <T> T withRetry(int maxAttempts, DbUtil.TxCallback<T> work) {
    for (int attempt = 1; ; attempt++) {
        try {
            return DbUtil.inTransaction(work);
        } catch (DataAccessException e) {
            if (attempt >= maxAttempts || !isRetryable(e)) {
                throw e;
            }
            // 退避 + 随机抖动，避免两个事务同步重试又撞一次
            long sleep = (1L << (attempt - 1)) * 50 + ThreadLocalRandom.current().nextInt(50);
            try { Thread.sleep(sleep); }
            catch (InterruptedException ie) { Thread.currentThread().interrupt(); throw e; }
        }
    }
}

private static boolean isRetryable(Throwable t) {
    while (t != null) {
        if (t instanceof SQLException se && "40001".equals(se.getSQLState())) {
            return true;      // 死锁(1213) 和锁等待超时(1205) 都是这个 SQLState
        }
        t = t.getCause();
    }
    return false;
}
```

三个要点：**只重试 `40001`**（其他异常重试没意义，还会放大问题）；**退避要带随机抖动**（否则两个事务同步重试会反复撞车）；**次数要有上限**（通常 3 次）。

### 坑 6：LIMIT 深分页

见 7.4 节。症状是「前几页很快，翻到第 1000 页要 10 秒」。解法是游标分页或延迟关联。

### 坑 7：SELECT * 的代价

见 7.1 节。三个代价：传大字段、破坏覆盖索引、列顺序变化导致按下标取值错位。

### 坑 8：`rs.getInt` 把 NULL 读成 0

见 15.4 节。**用包装类 + `getObject(col, Integer.class)`**。

### 坑 9：批处理忘了开 rewriteBatchedStatements

见 18.1 节。代码写对了但 URL 没加参数，提速几乎为 0。

### 坑 10：连接池连接失效

见 19.4 节。`maxLifetime` 必须小于 MySQL 的 `wait_timeout`，建议设 29 分钟。

### 坑 11：事务里 catch 了异常但没 rollback

见 17.5 节。连接会一直持锁。

### 坑 12：LEFT JOIN 的条件写在 WHERE 里

见 9.1 节。会让 `LEFT JOIN` 退化成 `INNER JOIN`。

---

## 22. 选型对比：JDBC / JdbcTemplate / MyBatis / JPA

| | **裸 JDBC** | **Spring JdbcTemplate** | **MyBatis** | **Spring Data JPA** |
|---|---|---|---|---|
| SQL 由谁写 | 你 | 你 | 你（XML 或注解） | **框架生成**（也能手写） |
| 模板代码 | 很多 | 少 | 少 | 几乎没有 |
| 结果映射 | 手写 | `RowMapper` | `ResultMap`，支持嵌套对象 | 全自动 |
| 动态 SQL | 手工拼 | 手工拼 | **`<if>` / `<foreach>` 标签，强** | Criteria API / 方法名推导 |
| 单表 CRUD | 全手写 | 手写 SQL | 可用插件生成 | **一行都不用写** |
| 复杂查询 / 报表 | 可控 | 可控 | **最适合** | 难，常要退回原生 SQL |
| 学习成本 | 低（但易写错） | 低 | 中 | **高**（懒加载、N+1、脏检查、二级缓存） |
| SQL 可控性 | 完全 | 完全 | 完全 | **差** —— 生成的 SQL 不直观，调优困难 |
| 缓存 | 无 | 无 | 一级/二级缓存 | 一级/二级缓存 |
| 国内使用率 | 低 | 中 | **最高** | 中 |

**怎么选：**

| 场景 | 选 |
|---|---|
| 学习、理解原理 | **裸 JDBC**（就是本文） |
| 工具脚本、数据迁移、几个表的小项目 | **JdbcTemplate** 或本文的 `DbUtil` |
| 典型国内业务系统（SQL 复杂、要做调优、报表多） | **MyBatis**（+ MyBatis-Plus 处理单表 CRUD） |
| 领域模型清晰、以单表和简单关联为主、团队熟悉 JPA | **Spring Data JPA** |
| 不想要 ORM 但想要类型安全的 SQL | **jOOQ**（SQL 用 Java DSL 写，编译期检查） |

**不管选哪个，本文的内容都不会白学：**

- 连接池配置（19 节）是所有方案共用的
- 事务的边界是 `Connection`（17.5）解释了 `@Transactional` 为什么有时不生效
- 索引和 `EXPLAIN`（10.5）是优化任何框架生成的 SQL 的前提
- SQL 注入的原理（13.3）解释了为什么 MyBatis 里要用 `#{}` 不用 `${}`

最后这条值得单独说：**MyBatis 的 `#{}` 编译成 `?` 占位符（安全），`${}` 是直接字符串替换（等于第 13.1 节的拼接，可被注入）。** 知道 JDBC 层的原理，就知道这两个符号的区别不是风格问题而是安全问题。

---

## 23. 速查表与练习题

### 23.1 SQL 速查

```sql
-- 建库建表
CREATE DATABASE db DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_0900_ai_ci;
CREATE TABLE t (
  id BIGINT NOT NULL AUTO_INCREMENT,
  name VARCHAR(50) NOT NULL,
  amount DECIMAL(12,2) NOT NULL DEFAULT 0.00,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id), UNIQUE KEY uk_name (name), KEY idx_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

ALTER TABLE t ADD COLUMN c INT NULL;
ALTER TABLE t MODIFY COLUMN c BIGINT NULL;
ALTER TABLE t ADD INDEX idx_c (c);

-- 增
INSERT INTO t (name, amount) VALUES ('a', 1.00), ('b', 2.00);
INSERT INTO t (name, amount) VALUES ('a', 9.00)
  ON DUPLICATE KEY UPDATE amount = VALUES(amount);

-- 改（条件写进 WHERE，用影响行数判断）
UPDATE t SET amount = amount - 10 WHERE id = 1 AND amount >= 10;

-- 删（永远带 WHERE，大表加 LIMIT）
DELETE FROM t WHERE id = 1;
DELETE FROM t WHERE created_at < '2026-01-01' ORDER BY id LIMIT 1000;

-- 查
SELECT * FROM t WHERE name LIKE 'a%' AND amount BETWEEN 1 AND 100;
SELECT * FROM t WHERE c IS NULL;                        -- NULL 只能用 IS
SELECT city, COUNT(*) n FROM t GROUP BY city HAVING n >= 2;
SELECT a.*, b.x FROM a LEFT JOIN b ON a.id = b.a_id;    -- 条件写 ON 不是 WHERE
SELECT * FROM t ORDER BY amount DESC, id DESC LIMIT 20 OFFSET 0;   -- 带唯一列兜底

-- 事务
START TRANSACTION; ... SAVEPOINT sp1; ... ROLLBACK TO sp1; COMMIT;

-- 诊断
EXPLAIN SELECT ...;                       -- 看 type / key / rows
SHOW INDEX FROM t;
SHOW PROCESSLIST;
SHOW ENGINE INNODB STATUS\G               -- 死锁现场
SELECT @@transaction_isolation, @@autocommit, @@time_zone;
SHOW VARIABLES LIKE 'max_connections';
```

### 23.2 JDBC 速查

```java
// 连接
String url = "jdbc:mysql://127.0.0.1:3306/db"
    + "?sslMode=DISABLED&allowPublicKeyRetrieval=true"
    + "&characterEncoding=UTF-8&connectionTimeZone=Asia/Shanghai"
    + "&rewriteBatchedStatements=true&cachePrepStmts=true&useServerPrepStmts=true";

// 查
try (Connection conn = ds.getConnection();
     PreparedStatement ps = conn.prepareStatement("SELECT id, age FROM users WHERE city = ?")) {
    ps.setString(1, city);                                  // 下标从 1
    try (ResultSet rs = ps.executeQuery()) {
        while (rs.next()) {                                 // 游标初始在第一行之前
            long id = rs.getLong("id");
            Integer age = rs.getObject("age", Integer.class);        // NULL 安全
            BigDecimal b = rs.getBigDecimal("balance");              // 钱用 BigDecimal
            LocalDateTime t = rs.getObject("created_at", LocalDateTime.class);
        }
    }
}

// 增（拿自增主键）
try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
    ps.executeUpdate();
    try (ResultSet k = ps.getGeneratedKeys()) { if (k.next()) id = k.getLong(1); }
}

// 事务
conn.setAutoCommit(false);
try { ...; conn.commit(); }
catch (Exception e) { conn.rollback(); throw e; }
finally { conn.setAutoCommit(true); conn.close(); }

// 批处理（URL 必须有 rewriteBatchedStatements=true）
for (int i = 0; i < n; i++) {
    ps.setXxx(...); ps.addBatch();
    if (i % 500 == 499) { ps.executeBatch(); ps.clearBatch(); }
}
ps.executeBatch();          // 收尾那一批，别漏

// 异常
catch (SQLException e) { e.getErrorCode(); e.getSQLState(); }   // 1062/23000 唯一键；40001 重试
```

### 23.3 「永远 / 永远不」清单

| 永远 | 永远不 |
|---|---|
| 用 `PreparedStatement` 和 `?` | 拼接 SQL 字符串 |
| 用 try-with-resources | 手写 `finally` 关连接 |
| 从连接池拿连接 | 每次 `DriverManager.getConnection()` |
| 金额用 `DECIMAL` / `BigDecimal` | 金额用 `DOUBLE` / `double` |
| 字符集用 `utf8mb4` | 用 MySQL 的 `utf8`（=`utf8mb3`） |
| 业务时间用 `DATETIME` + `LocalDateTime` | 用 `java.util.Date` / `INT` 存时间戳 |
| 主键用 `BIGINT AUTO_INCREMENT` | 主键用 `INT` 或 UUID 字符串 |
| `UPDATE`/`DELETE` 带 `WHERE` 且走索引 | 不带 `WHERE` 或 `WHERE` 列没索引 |
| 包装类 + `getObject(c, T.class)` | `getInt` 读可能为 NULL 的列 |
| `ORDER BY` 带唯一列兜底 | 分页只按非唯一列排序 |
| `catch` 里 `rollback` | 捕获异常后什么都不做 |
| `NOT EXISTS` 代替 `NOT IN` | `NOT IN (子查询)` 不排除 NULL |
| `LEFT JOIN` 的附加条件写 `ON` | 写在 `WHERE` 里 |
| 做 upsert 用 `ON DUPLICATE KEY UPDATE` | 用 `REPLACE INTO` |
| 唯一约束靠唯一索引 | 靠「先查再插」 |

### 23.4 分级练习题

**初级（第 1–9 节）**

1. 建一张 `products` 表：主键自增、商品名唯一、价格两位小数、库存非负、创建时间自动填充。写出完整 `CREATE TABLE`。
2. `users` 表里 `age` 有 NULL。写一条 SQL 统计出「年龄 30 以上」「30 及以下」「未填写」三类各多少人，一次查询出三列。
3. 为什么 `SELECT COUNT(*)` 是 7 而 `SELECT COUNT(age)` 是 6？`AVG(age)` 的分母是几？
4. 写一条 SQL 查出**每个用户的订单数和总金额**，包括一笔订单都没有的用户。说明为什么要用 `COUNT(o.id)` 而不是 `COUNT(*)`。
5. 下面两条 SQL 结果不同，解释原因：
   ```sql
   SELECT u.username, o.order_no FROM users u LEFT JOIN orders o ON u.id=o.user_id WHERE o.status='PAID';
   SELECT u.username, o.order_no FROM users u LEFT JOIN orders o ON u.id=o.user_id AND o.status='PAID';
   ```
6. `DELETE` / `TRUNCATE` / `DROP` 三者在「能否回滚」「自增值」「速度」上各有什么区别？

**中级（第 10–18 节）**

7. 联合索引 `(city, age, status)` 下，判断这几个查询能用到索引的哪几列：
   - `WHERE city='北京' AND status=1`
   - `WHERE age=28 AND city='北京'`
   - `WHERE city='北京' AND age>28 AND status=1`
   - `WHERE city LIKE '北%'`
8. `WHERE YEAR(created_at)=2026` 为什么不走索引？改写成等价的、能走索引的形式。
9. 写出转账方法，要求：余额不足不能扣、任何一步失败整体回滚、不会因为并发出现丢失更新。
10. 一个事务里先 `SELECT balance` 得到 1000，期间别人改成 3000 并提交。在 MySQL 默认隔离级别下，此时执行 `UPDATE users SET balance = balance + 1` 的结果是多少？为什么？
11. 批量插入 1 万行，`addBatch` 写法正确但耗时和逐条执行差不多。检查哪两个地方？
12. `executeUpdate()` 返回 0，但你确认 `WHERE` 条件是能命中的。给出两种可能的原因。

**进阶（第 19–22 节）**

13. `maximumPoolSize` 设成 200 会发生什么？应该怎么确定这个值？
14. 应用跑了 8 小时后第一个请求总是报 `Communications link failure`，之后又正常。原因和解法？
15. 实现一个「死锁自动重试」的事务包装方法，说明为什么只重试 `SQLState=40001`、为什么退避要加随机抖动。
16. `conn.close()` 在用连接池和不用连接池时，语义有什么不同？为什么用了连接池还是要写 `close()`？
17. MyBatis 里 `#{}` 和 `${}` 的区别是什么？用第 13 节的原理解释。
18. 一个方法里调用了两个 DAO 方法，各自内部都 `ds.getConnection()`。为什么它们不在同一个事务里？两种修复思路。

---

## 24. 附录：Maven 版依赖

本仓库的 demo 不用构建工具（见 [`demo/jdbc/README.md`](demo/jdbc/README.md)）。想用 Maven 的话，建一个 `pom.xml`：

```xml
<?xml version="1.0" encoding="UTF-8"?>
<project xmlns="http://maven.apache.org/POM/4.0.0"
         xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
         xsi:schemaLocation="http://maven.apache.org/POM/4.0.0
                             http://maven.apache.org/xsd/maven-4.0.0.xsd">
  <modelVersion>4.0.0</modelVersion>

  <groupId>com.example</groupId>
  <artifactId>jdbc-demo</artifactId>
  <version>1.0-SNAPSHOT</version>

  <properties>
    <maven.compiler.release>21</maven.compiler.release>
    <project.build.sourceEncoding>UTF-8</project.build.sourceEncoding>
  </properties>

  <dependencies>
    <!-- MySQL 驱动。注意坐标是 com.mysql:mysql-connector-j，
         老坐标 mysql:mysql-connector-java 已废弃 -->
    <dependency>
      <groupId>com.mysql</groupId>
      <artifactId>mysql-connector-j</artifactId>
      <version>26.10.0</version>
    </dependency>

    <!-- 连接池 -->
    <dependency>
      <groupId>com.zaxxer</groupId>
      <artifactId>HikariCP</artifactId>
      <version>7.1.0</version>
    </dependency>

    <!-- HikariCP 依赖 slf4j 门面。不加会打警告，不影响功能。
         要看到日志再加一个实现（比如 slf4j-simple 或 logback-classic） -->
    <dependency>
      <groupId>org.slf4j</groupId>
      <artifactId>slf4j-api</artifactId>
      <version>2.0.17</version>
    </dependency>
    <dependency>
      <groupId>org.slf4j</groupId>
      <artifactId>slf4j-simple</artifactId>
      <version>2.0.17</version>
      <scope>runtime</scope>
    </dependency>
  </dependencies>
</project>
```

Gradle 版：

```kotlin
dependencies {
    implementation("com.mysql:mysql-connector-j:26.10.0")
    implementation("com.zaxxer:HikariCP:7.1.0")
    implementation("org.slf4j:slf4j-api:2.0.17")
    runtimeOnly("org.slf4j:slf4j-simple:2.0.17")
}
```

---

## 25. 一句话总结

**SQL 这边**：字符集 `utf8mb4`、主键 `BIGINT AUTO_INCREMENT`、金额 `DECIMAL`、时间 `DATETIME`；`WHERE` 要走索引、联合索引遵守最左前缀、范围条件放最后；`NULL` 只能用 `IS NULL` 判断，它会让 `COUNT`、`AVG`、`NOT IN` 的结果不符合直觉。

**Java 这边**：参数永远 `?` 交给 `PreparedStatement`、连接永远从池里拿、资源永远 try-with-resources、事务永远 `catch` 里 `rollback`、可空列永远用包装类 `getObject`、批处理永远记得开 `rewriteBatchedStatements=true`。

**两边都对了，剩下的就是业务逻辑。**

---

## 相关文档

- [Java 基础之文件读取](Java基础之文件读取.md) —— 配置、日志、导入导出用文件，业务数据用数据库
- [Java 基础之多线程](Java%20基础之多线程.md) —— 连接池的大小与线程池的大小是同一类问题
- [Java 基础之日期类](Java基础之日期类.md) —— `LocalDateTime` 与时区的细节
- [Java基础之包装类](Java基础之包装类.md) —— 为什么可空列要用 `Integer` 不用 `int`

## 参考来源

- [MySQL 8.4 参考手册 · Native Pluggable Authentication](https://dev.mysql.com/doc/refman/8.4/en/native-pluggable-authentication.html)
- [MySQL Connector/J · 与 MySQL 和 Java 版本的兼容性](https://dev.mysql.com/doc/connector-j/en/connector-j-versions.html)
- [MySQL Connector/J · 安全相关连接属性（`sslMode` 取代 `useSSL`）](https://dev.mysql.com/doc/connector-j/en/connector-j-connp-props-security.html)
- [Maven Central · com.mysql:mysql-connector-j](https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/)
- [Maven Central · com.zaxxer:HikariCP](https://repo1.maven.org/maven2/com/zaxxer/HikariCP/)

> 外部来源的内容均已改写、摘要，以符合授权要求。
