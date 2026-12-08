# MyBatis 配套代码

对应文档：[Java 框架之 MyBatis](../../Java框架之MyBatis.md)，类名编号和文档章节号一一对应
（`S07DynamicSql` = 第 7 节）。

**不需要装 MySQL**：默认连的是 H2 内存库（`MODE=MySQL`），下好 jar 就能跑，
跑完进程退出，数据自动消失，不会碰你本机任何数据库。

---

## 一、下 jar

```bash
cd lib
for u in \
  https://repo1.maven.org/maven2/org/mybatis/mybatis/3.5.19/mybatis-3.5.19.jar \
  https://repo1.maven.org/maven2/ognl/ognl/3.4.6/ognl-3.4.6.jar \
  https://repo1.maven.org/maven2/org/javassist/javassist/3.30.2-GA/javassist-3.30.2-GA.jar \
  https://repo1.maven.org/maven2/com/h2database/h2/2.3.232/h2-2.3.232.jar \
  https://repo1.maven.org/maven2/com/github/pagehelper/pagehelper/6.1.0/pagehelper-6.1.0.jar \
  https://repo1.maven.org/maven2/com/github/jsqlparser/jsqlparser/4.9/jsqlparser-4.9.jar \
; do curl -O "$u"; done
cd ..
```

谁依赖谁：

| jar | 干什么 | 能不要吗 |
|---|---|---|
| `mybatis` | 主体 | 不能 |
| `ognl` | 解析 `<if test="...">` 里的表达式 | 用动态 SQL 就不能少 |
| `javassist` | 生成代理类（延迟加载等） | 不能 |
| `h2` | 内存数据库，当驱动用 | 换成 MySQL 驱动也行 |
| `pagehelper` + `jsqlparser` | 第 11 节的分页插件 | 只跑别的 demo 可以不要，但要同时去掉 `mybatis-config.xml` 里的 `<plugins>` |

## 二、编译

```bash
javac -encoding UTF-8 -cp "lib/*" -d build $(find src -name '*.java')
```

## 三、运行

classpath 里要带上 `resources`，MyBatis 是从 classpath 读 `mybatis-config.xml` 和 Mapper XML 的。

```bash
java -cp "build:resources:lib/*" com.example.demo.S03Crud
```

八个可运行类：

| 类 | 对应章节 | 看什么 |
|---|---|---|
| `S03Crud` | 3 | 增删改查、`useGeneratedKeys` 回填主键、不 commit 会被回滚 |
| `S04Params` | 4 | `#{}` 挡住注入，`${}` 被注入后整表泄漏；白名单排序列 |
| `S06Mapping` | 5、6 | `resultMap`、`association`、`collection` 的 JOIN 与嵌套两种写法 |
| `S07DynamicSql` | 7 | `if / where / set / foreach / choose / include` |
| `S08Annotation` | 8 | `@Select` / `@Insert` / `@Options` / `@Results` |
| `S09Cache` | 9 | 用 `==` 判断是否命中缓存；一级、二级缓存的失效时机 |
| `S11Page` | 11 | PageHelper 物理分页、`startPage` 只作用于下一条查询 |
| `S12Pitfalls` | 12 | 让 `Invalid bound statement`、`in ()` 语法错误真的报出来 |

一次全跑：

```bash
for c in S03Crud S04Params S06Mapping S07DynamicSql S08Annotation S09Cache S11Page S12Pitfalls; do
  echo "########## $c"; java -cp "build:resources:lib/*" com.example.demo.$c
done
```

## 四、目录

```
src/com/example/
  entity/      User、Dept（User 里留了 dept 字段，Dept 里留了 users 字段）
  mapper/      UserMapper、DeptMapper、CachedUserMapper、UserAnnoMapper、BrokenMapper
  util/        MyBatisUtil（工厂单例 + 每次运行重建 schema）
  demo/        八个 main
resources/
  mybatis-config.xml   全局配置（settings / plugins / environments / mappers）
  db.properties        数据源配置，想换 MySQL 改这里
  mapper/*.xml         SQL
  sql/schema.sql       建表 + 5 个用户 3 个部门
```

`BrokenMapper` 是故意留的：它注册了但没有任何 SQL，专门用来复现
`Invalid bound statement (not found)`。

## 五、换成本机 MySQL 跑

1. 建库：`mysql -u root -p -e "create database mybatis_demo default charset utf8mb4"`
2. 导表：`mysql -u root -p mybatis_demo < resources/sql/schema.sql`
   （H2 的 `timestamp default current_timestamp` 和 `auto_increment` 在 MySQL 8 下同样可用）
3. 下驱动：`curl -O https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/9.1.0/mysql-connector-j-9.1.0.jar`（放 `lib/`）
4. 改 `resources/db.properties`：把注释里的四行 MySQL 配置放开，注释掉 H2 那四行
5. 把 `mybatis-config.xml` 里 PageHelper 的 `helperDialect` 从 `h2` 改成 `mysql`
6. 删掉 `MyBatisUtil` 的 `initSchema()` 调用，或者接受它每次运行都重建这两张表

想看 MyBatis 实际发出的 SQL，把 `db.properties` 里的
`mybatis.logImpl=NO_LOGGING` 改成 `STDOUT_LOGGING`。

## 六、实测环境

JDK 21.0.11 / macOS / MyBatis 3.5.19 / H2 2.3.232 / PageHelper 6.1.0。
八个类全部实际运行通过，文档里标注「实测」的输出来自这里。
