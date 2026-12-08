# Java 框架之 MyBatis

> MyBatis 是**半自动 ORM**：实体和结果集的映射它帮你做，SQL 自己写。
> 和 JDBC 相比，它省掉了 `PreparedStatement`、`ResultSet`、连接关闭这些样板代码；和 Hibernate 相比，它把 SQL 的控制权留给你。
>
> 本文代码片段省略 import，是讲解用的最小版本。
> 配套可运行工程：[`demo/mybatis/`](demo/mybatis/README.md)，类名编号与本文章节号对应，
> 默认连 H2 内存库，**不用装 MySQL**，下好 jar 就能跑（JDK 21.0.11 / MyBatis 3.5.19 实测通过）。

---

## 目录

1. [MyBatis 解决什么问题](#1-mybatis-解决什么问题)
2. [核心组件与执行流程](#2-核心组件与执行流程)
3. [最小可用示例](#3-最小可用示例)
4. [参数传递：`#{}` 与 `${}`](#4-参数传递-与-)
5. [结果映射 resultMap](#5-结果映射-resultmap)
6. [关联查询：一对一、一对多](#6-关联查询一对一一对多)
7. [动态 SQL](#7-动态-sql)
8. [注解方式](#8-注解方式)
9. [缓存](#9-缓存)
10. [与 Spring Boot 整合](#10-与-spring-boot-整合)
11. [分页](#11-分页)
12. [易踩的坑](#12-易踩的坑)

---

## 1. MyBatis 解决什么问题

一段查询用户的 JDBC 代码：

```java
String sql = "select id, user_name, age from t_user where id = ?";
try (Connection conn = dataSource.getConnection();
     PreparedStatement ps = conn.prepareStatement(sql)) {
    ps.setLong(1, id);
    try (ResultSet rs = ps.executeQuery()) {
        if (rs.next()) {
            User u = new User();
            u.setId(rs.getLong("id"));
            u.setUserName(rs.getString("user_name"));
            u.setAge(rs.getInt("age"));
            return u;
        }
    }
}
return null;
```

换成 MyBatis 之后，Java 侧只剩一个接口方法：

```java
User findById(Long id);
```

剩下的参数设置、结果集遍历、字段到属性的映射、资源关闭，都由 MyBatis 完成。

MyBatis 负责的四件事：**SQL 的管理、参数的绑定、结果的映射、会话与缓存**。
MyBatis 不负责的事：替你生成复杂 SQL、替你做数据库方言适配（这部分交给 MyBatis-Plus 或自己写）。

---

## 2. 核心组件与执行流程

| 组件 | 作用 | 生命周期 |
| --- | --- | --- |
| `SqlSessionFactoryBuilder` | 读配置，构建工厂 | 用完即弃 |
| `SqlSessionFactory` | 创建会话，重量级对象 | 应用级单例 |
| `SqlSession` | 一次数据库会话，**非线程安全** | 一个请求/方法 |
| `Mapper` 接口 | 由 JDK 动态代理生成实现 | 跟随 SqlSession |
| `Executor` | 真正执行 SQL，管一级缓存 | 跟随 SqlSession |

一次调用的链路：

```
mapper.findById(1L)
  → MapperProxy.invoke()                  // 动态代理拦截
  → MappedStatement                       // 根据 全限定方法名 找到对应 SQL
  → Executor (SimpleExecutor)             // 先查一级缓存
  → StatementHandler                      // 创建 PreparedStatement
  → ParameterHandler + TypeHandler        // Java 类型 → JDBC 类型
  → JDBC 执行
  → ResultSetHandler + TypeHandler        // JDBC 类型 → Java 类型
  → User 对象
```

面试里问「MyBatis 四大对象」，指的就是 `Executor`、`StatementHandler`、`ParameterHandler`、`ResultSetHandler`，插件（`Interceptor`）也只能拦截这四个。

---

## 3. 最小可用示例

**建表**

```sql
create table t_user (
    id          bigint       primary key auto_increment,
    user_name   varchar(50)  not null,
    age         int,
    dept_id     bigint,
    create_time datetime     default current_timestamp
);
```

**实体**

```java
public class User {
    private Long id;
    private String userName;
    private Integer age;
    private Long deptId;
    private LocalDateTime createTime;
    // getter / setter 省略
}
```

**Mapper 接口**

```java
public interface UserMapper {
    User findById(Long id);
    List<User> findByAgeRange(int min, int max);
    int insert(User user);
    int updateAge(@Param("id") Long id, @Param("age") Integer age);
    int deleteById(Long id);
}
```

**Mapper XML**（`resources/mapper/UserMapper.xml`，namespace 必须等于接口全限定名）

```xml
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE mapper PUBLIC "-//mybatis.org//DTD Mapper 3.0//EN"
        "http://mybatis.org/dtd/mybatis-3-mapper.dtd">
<mapper namespace="com.example.mapper.UserMapper">

    <select id="findById" resultType="com.example.entity.User">
        select id, user_name, age, dept_id, create_time
        from t_user
        where id = #{id}
    </select>

    <select id="findByAgeRange" resultType="com.example.entity.User">
        select id, user_name, age from t_user
        where age between #{param1} and #{param2}
    </select>

    <!-- 回填自增主键到 user.id -->
    <insert id="insert" useGeneratedKeys="true" keyProperty="id">
        insert into t_user (user_name, age, dept_id)
        values (#{userName}, #{age}, #{deptId})
    </insert>

    <update id="updateAge">
        update t_user set age = #{age} where id = #{id}
    </update>

    <delete id="deleteById">
        delete from t_user where id = #{id}
    </delete>
</mapper>
```

**全局配置**（`resources/mybatis-config.xml`，纯 MyBatis 用法；Spring Boot 下用 `application.yml` 代替）

```xml
<configuration>
    <settings>
        <!-- user_name → userName，省掉一堆 resultMap -->
        <setting name="mapUnderscoreToCamelCase" value="true"/>
        <setting name="logImpl" value="STDOUT_LOGGING"/>
    </settings>

    <environments default="dev">
        <environment id="dev">
            <transactionManager type="JDBC"/>
            <dataSource type="POOLED">
                <property name="driver" value="com.mysql.cj.jdbc.Driver"/>
                <property name="url"
                          value="jdbc:mysql://localhost:3306/demo?serverTimezone=Asia/Shanghai"/>
                <property name="username" value="root"/>
                <property name="password" value="root"/>
            </dataSource>
        </environment>
    </environments>

    <mappers>
        <mapper resource="mapper/UserMapper.xml"/>
    </mappers>
</configuration>
```

**调用**

```java
InputStream in = Resources.getResourceAsStream("mybatis-config.xml");
SqlSessionFactory factory = new SqlSessionFactoryBuilder().build(in);

try (SqlSession session = factory.openSession()) {   // 默认不自动提交
    UserMapper mapper = session.getMapper(UserMapper.class);

    User u = new User();
    u.setUserName("张三");
    u.setAge(20);
    mapper.insert(u);
    System.out.println("自增主键 = " + u.getId());

    System.out.println(mapper.findById(u.getId()));

    session.commit();        // 写操作一定要提交
}
```

---

## 4. 参数传递：`#{}` 与 `${}`

这是 MyBatis 最该记住的一条规则。

| | `#{}` | `${}` |
| --- | --- | --- |
| 生成的 SQL | 占位符 `?` | 字符串直接拼接 |
| 底层 | `PreparedStatement.setXxx` | SQL 文本替换 |
| SQL 注入 | 安全 | **有风险** |
| 适用 | 所有值参数 | 表名、列名、`order by` 字段 |

```xml
<!-- 正确：值用 #{} -->
<select id="findByName" resultType="User">
    select * from t_user where user_name = #{name}
</select>

<!-- 动态列名只能用 ${}，且必须在 Java 侧做白名单校验 -->
<select id="findOrderBy" resultType="User">
    select * from t_user order by ${column} desc
</select>
```

```java
private static final Set<String> SORTABLE = Set.of("age", "create_time");

public List<User> list(String column) {
    if (!SORTABLE.contains(column)) {
        throw new IllegalArgumentException("非法排序字段: " + column);
    }
    return userMapper.findOrderBy(column);
}
```

多参数时加 `@Param`，否则 XML 里只能用 `param1`、`arg0` 这种名字：

```java
List<User> search(@Param("name") String name, @Param("age") Integer age);
```

模糊查询不要写成 `'%${name}%'`，用：

```xml
where user_name like concat('%', #{name}, '%')
```

---

## 5. 结果映射 resultMap

字段名和属性名对不上、或者需要嵌套对象时，用 `resultMap` 而不是 `resultType`。

```xml
<resultMap id="userMap" type="com.example.entity.User">
    <id     property="id"         column="id"/>
    <result property="userName"   column="user_name"/>
    <result property="age"        column="age"/>
    <result property="createTime" column="create_time"/>
</resultMap>

<select id="findById" resultMap="userMap">
    select id, user_name, age, create_time from t_user where id = #{id}
</select>
```

`<id>` 不只是装饰：MyBatis 用它判断「这几行是不是同一个对象」，一对多映射时必须写对，否则会出现重复对象。

开了 `mapUnderscoreToCamelCase` 之后，上面这种纯平铺映射基本不用写了，`resultMap` 留给关联查询。

---

## 6. 关联查询：一对一、一对多

**一对一 `<association>`**：一个用户属于一个部门。

```xml
<resultMap id="userWithDept" type="User">
    <id     property="id"       column="id"/>
    <result property="userName" column="user_name"/>
    <association property="dept" javaType="Dept">
        <id     property="id"   column="dept_id"/>
        <result property="name" column="dept_name"/>
    </association>
</resultMap>

<select id="findWithDept" resultMap="userWithDept">
    select u.id, u.user_name, d.id as dept_id, d.name as dept_name
    from t_user u left join t_dept d on u.dept_id = d.id
    where u.id = #{id}
</select>
```

**一对多 `<collection>`**：一个部门下有多个用户。

```xml
<resultMap id="deptWithUsers" type="Dept">
    <id     property="id"   column="d_id"/>
    <result property="name" column="d_name"/>
    <collection property="users" ofType="User">
        <id     property="id"       column="u_id"/>
        <result property="userName" column="u_name"/>
    </collection>
</resultMap>

<select id="findDeptWithUsers" resultMap="deptWithUsers">
    select d.id as d_id, d.name as d_name,
           u.id as u_id, u.user_name as u_name
    from t_dept d left join t_user u on u.dept_id = d.id
    where d.id = #{id}
</select>
```

JOIN 后列名容易重名（两边都有 `id`、`name`），**一定要起别名**，否则映射会取错列。

嵌套查询（`select` 属性）写起来更简单，但会产生 N+1 次查询：

```xml
<collection property="users" column="id" ofType="User"
            select="com.example.mapper.UserMapper.findByDeptId"/>
```

列表场景优先用 JOIN；确实需要嵌套查询时，配合 `lazyLoadingEnabled=true` 延迟加载。

---

## 7. 动态 SQL

最常用的五个标签。

**`<if>` + `<where>`**：`<where>` 会自动去掉开头多余的 `and`。

```xml
<select id="search" resultType="User">
    select * from t_user
    <where>
        <if test="name != null and name != ''">
            and user_name like concat('%', #{name}, '%')
        </if>
        <if test="minAge != null">
            and age &gt;= #{minAge}
        </if>
        <if test="deptId != null">
            and dept_id = #{deptId}
        </if>
    </where>
</select>
```

**`<set>`**：自动去掉结尾多余的逗号，做选择性更新。

```xml
<update id="updateSelective">
    update t_user
    <set>
        <if test="userName != null">user_name = #{userName},</if>
        <if test="age != null">age = #{age},</if>
    </set>
    where id = #{id}
</update>
```

**`<foreach>`**：`in` 查询和批量插入。

```xml
<select id="findByIds" resultType="User">
    select * from t_user
    where id in
    <foreach collection="ids" item="id" open="(" separator="," close=")">
        #{id}
    </foreach>
</select>

<insert id="batchInsert">
    insert into t_user (user_name, age) values
    <foreach collection="list" item="u" separator=",">
        (#{u.userName}, #{u.age})
    </foreach>
</insert>
```

```java
List<User> findByIds(@Param("ids") List<Long> ids);
int batchInsert(@Param("list") List<User> users);
```

> `in` 的元素数量要设上限（比如 1000），空集合会生成 `in ()` 导致语法错误，调用前先判空。

**`<choose>`**：相当于 switch，只命中一个分支。

```xml
<choose>
    <when test="type == 1">and age &lt; 18</when>
    <when test="type == 2">and age between 18 and 60</when>
    <otherwise>and age &gt; 60</otherwise>
</choose>
```

**`<sql>` + `<include>`**：复用列清单。

```xml
<sql id="baseColumns">id, user_name, age, dept_id, create_time</sql>

<select id="findAll" resultType="User">
    select <include refid="baseColumns"/> from t_user
</select>
```

XML 里 `<` 和 `&` 要转义（`&lt;`、`&amp;`），或者整段包进 `<![CDATA[ ... ]]>`。

---

## 8. 注解方式

简单 SQL 可以不写 XML：

```java
public interface UserMapper {

    @Select("select id, user_name, age from t_user where id = #{id}")
    User findById(Long id);

    @Insert("insert into t_user (user_name, age) values (#{userName}, #{age})")
    @Options(useGeneratedKeys = true, keyProperty = "id")
    int insert(User user);

    @Update("update t_user set age = #{age} where id = #{id}")
    int updateAge(@Param("id") Long id, @Param("age") Integer age);

    @Delete("delete from t_user where id = #{id}")
    int deleteById(Long id);
}
```

实践上的分工：**单表简单 CRUD 用注解，动态 SQL 和关联映射用 XML**。注解里用 `<script>` 拼动态 SQL 可读性很差，不如直接写 XML。同一个方法不能同时有注解 SQL 和 XML 定义，会报冲突。

---

## 9. 缓存

**一级缓存**：`SqlSession` 级别，默认开启。同一个会话里查同一条记录第二次不发 SQL；执行任何 `insert/update/delete` 或 `commit` 后清空。

```java
try (SqlSession session = factory.openSession()) {
    UserMapper m = session.getMapper(UserMapper.class);
    m.findById(1L);   // 发 SQL
    m.findById(1L);   // 命中一级缓存，不发 SQL
}
```

Spring 环境下，一级缓存的范围是一个事务。没有事务时每次 Mapper 调用都是新 SqlSession，缓存等于没有。

**二级缓存**：namespace 级别，跨会话，需要显式开启。

```xml
<mapper namespace="com.example.mapper.UserMapper">
    <cache eviction="LRU" flushInterval="60000" size="512" readOnly="false"/>
</mapper>
```

二级缓存的问题是多表关联时很容易读到脏数据（A 表的缓存不会因为 B 表更新而失效），多节点部署时各节点缓存也不一致。**生产环境一般关掉 MyBatis 二级缓存，用 Redis + Spring Cache 在业务层做缓存**，失效时机自己控制。

---

## 10. 与 Spring Boot 整合

**依赖**

```xml
<dependency>
    <groupId>org.mybatis.spring.boot</groupId>
    <artifactId>mybatis-spring-boot-starter</artifactId>
    <version>3.0.3</version>
</dependency>
<dependency>
    <groupId>com.mysql</groupId>
    <artifactId>mysql-connector-j</artifactId>
</dependency>
```

**application.yml**

```yaml
spring:
  datasource:
    url: jdbc:mysql://localhost:3306/demo?serverTimezone=Asia/Shanghai&useUnicode=true&characterEncoding=utf8
    username: root
    password: root
    driver-class-name: com.mysql.cj.jdbc.Driver

mybatis:
  mapper-locations: classpath:mapper/*.xml
  type-aliases-package: com.example.entity
  configuration:
    map-underscore-to-camel-case: true
    # 开发期打印 SQL，生产改回默认
    log-impl: org.apache.ibatis.logging.stdout.StdOutImpl
```

**扫描 Mapper**：接口上加 `@Mapper`，或者在启动类上统一声明（推荐，接口更干净）：

```java
@SpringBootApplication
@MapperScan("com.example.mapper")
public class Application { }
```

**Service 里使用**

```java
@Service
public class UserService {

    private final UserMapper userMapper;

    public UserService(UserMapper userMapper) {   // 构造器注入
        this.userMapper = userMapper;
    }

    @Transactional(rollbackFor = Exception.class)
    public void transfer(Long fromId, Long toId) {
        userMapper.updateAge(fromId, 30);
        userMapper.updateAge(toId, 40);
    }
}
```

有了 Spring 的事务管理，不需要再手动 `session.commit()`。

> Maven 默认不打包 `src/main/java` 下的 XML。Mapper XML 放 `src/main/resources/mapper/` 最省事；若要和接口同目录，需在 `pom.xml` 的 `<build><resources>` 里加 `**/*.xml`。

---

## 11. 分页

`RowBounds` 是内存分页（把全部结果查出来再截取），数据量大时不能用。实际项目用 PageHelper：

```xml
<dependency>
    <groupId>com.github.pagehelper</groupId>
    <artifactId>pagehelper-spring-boot-starter</artifactId>
    <version>2.1.0</version>
</dependency>
```

```java
public PageInfo<User> page(int pageNum, int pageSize, String name) {
    PageHelper.startPage(pageNum, pageSize);      // 紧跟其后的第一条查询被分页
    List<User> list = userMapper.search(name);    // SQL 自动加 limit，并多查一次 count
    return new PageInfo<>(list);
}
```

`startPage` 只对**紧随其后的第一次查询**生效，中间不要插入别的语句，否则分页参数会残留在 ThreadLocal 里污染后续查询。

---

## 12. 易踩的坑

1. **`${}` 拼接用户输入** → SQL 注入。值一律用 `#{}`。
2. **`namespace` 写错或 XML 没被打包** → `Invalid bound statement (not found)`。先确认 namespace 等于接口全限定名、方法名与 `id` 一致、`target/classes` 下有这个 XML。
3. **忘记 `commit`**：纯 MyBatis 下 `openSession()` 默认手动提交，写操作不提交等于没执行。
4. **`SqlSession` 当成单例共享** → 线程不安全。它应该是方法级/请求级的。
5. **`insert` 不回填主键**：需要 `useGeneratedKeys="true" keyProperty="id"`。
6. **一对多 `resultMap` 漏写 `<id>`** → 同一个父对象被拆成多条，或子集合被覆盖。
7. **`<foreach>` 传空集合** → `in ()` 语法错误。调用前判空。
8. **用 `<foreach>` 做超大批量插入**：SQL 长度受 `max_allowed_packet` 限制，建议每 500~1000 条切一批。
9. **参数名丢失**：不加 `@Param` 又没开 `-parameters` 编译参数时，XML 里取不到名字。多参数一律加 `@Param`。
10. **`select *`**：表结构一变映射就出问题，显式列出字段（用 `<sql>` 复用）。
11. **布尔/日期类型**：时间统一用 `LocalDateTime`，不要用 `java.util.Date`；必要时自定义 `TypeHandler`。

---

## 小结

- MyBatis = 自己写 SQL + 自动映射，核心是 `SqlSession`、`Mapper` 代理、`MappedStatement`。
- `#{}` 是占位符（安全），`${}` 是拼接（只用于表名/列名且必须白名单）。
- `resultMap` 处理字段不一致和关联对象，`<id>` 必须写。
- 动态 SQL 记住 `if / where / set / foreach / choose` 五个标签够用 90%。
- 一级缓存默认开、作用域是会话（Spring 下是事务）；二级缓存生产环境建议关掉。
- Spring Boot 下只需配 `mapper-locations` + `@MapperScan`，事务交给 `@Transactional`。

下一步可以看 **MyBatis-Plus**（省掉单表 CRUD 的 XML）和 **MyBatis 插件机制**（`Interceptor` 实现分页、SQL 耗时监控、字段加密）。

---

## 附：配套代码

[`demo/mybatis/`](demo/mybatis/README.md)，八个 main 覆盖第 3～12 节，H2 内存库，不依赖 MySQL。

```bash
cd demo/mybatis
# 先按 README 把 6 个 jar 下到 lib/
javac -encoding UTF-8 -cp "lib/*" -d build $(find src -name '*.java')
java -cp "build:resources:lib/*" com.example.demo.S04Params
```

几个值得亲手跑一遍的输出（均为实测）：

```
=== #{} 占位符：参数被当成一个普通字符串 ===
命中 0 条（注入失败，正确）
=== ${} 拼接：SQL 结构被改写 ===
命中 5 条（整张表被拖走）          <- 载荷是 x' or '1'='1

=== 一级缓存 ===
a == b ? true                     <- 同一会话第二次查，返回的是同一个对象
update 之后 a == c ? false        <- 写操作清空了一级缓存

=== 坑 2 ===
BindingException: Invalid bound statement (not found): com.example.mapper.BrokenMapper.findById
```
