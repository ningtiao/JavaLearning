# 第三方 jar

本仓库其他 demo 都是零依赖纯 JDK，这一个不是 —— 操作 MySQL 必须有驱动。
jar 不入库（见 `../.gitignore`），自己下载到这个目录。

## 必需：MySQL 驱动

```bash
cd demo/jdbc/lib
curl -O https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/26.10.0/mysql-connector-j-26.10.0.jar
```

| 项 | 说明 |
|---|---|
| Maven 坐标 | `com.mysql:mysql-connector-j` —— 老坐标 `mysql:mysql-connector-java` 已废弃 |
| 版本 | 26.10.0（2026-10-21）。8.4 之后改用年月编号，26.10 接替 9.7 系列 |
| 驱动类名 | `com.mysql.cj.jdbc.Driver` —— 不是老的 `com.mysql.jdbc.Driver` |
| 编译所需 JDK | JDK 8+ |
| 服务器要求 | MySQL Server 8.4+ |

用的是 MySQL 8.0 服务器的话，换成 `9.4.0` 这类 9.x 版本更稳妥。

## 可选：连接池（第 19、20 节需要）

```bash
curl -O https://repo1.maven.org/maven2/com/zaxxer/HikariCP/7.1.0/HikariCP-7.1.0.jar
curl -O https://repo1.maven.org/maven2/org/slf4j/slf4j-api/2.0.17/slf4j-api-2.0.17.jar
```

HikariCP 7.1.0 要求 JDK 11+，并且依赖 `slf4j-api`。少了 slf4j 只会在启动时打一行警告，功能不受影响，但建议一起下。

只想跑第 12～18 节的示例（不涉及连接池）的话，只下 MySQL 驱动就够。

## 下完检查

```bash
ls -la demo/jdbc/lib/*.jar

# 确认驱动里有 SPI 注册文件（文档第 11 节解释了为什么不需要 Class.forName）
unzip -p lib/mysql-connector-j-26.10.0.jar META-INF/services/java.sql.Driver
# 应该输出：com.mysql.cj.jdbc.Driver
```

## 参考

- [Maven Central · mysql-connector-j](https://repo1.maven.org/maven2/com/mysql/mysql-connector-j/)
- [Maven Central · HikariCP](https://repo1.maven.org/maven2/com/zaxxer/HikariCP/)
- [MySQL Connector/J 版本兼容性](https://dev.mysql.com/doc/connector-j/en/connector-j-versions.html)
