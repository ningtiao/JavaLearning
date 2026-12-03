先默认你的方向是 Java 后端开发（如果目标是 Android、大数据或客户端，路线会不一样）。下面这条路线按“能独立做项目、能面试”来设计，不是把网上的知识点罗列一遍。

路线总览
阶段	时间（每天 2~3h）	核心内容	产出
1. 语言基础	4~6 周	语法、OOP、String、集合、异常、泛型、IO、Stream	控制台小项目
2. 进阶基础	6~8 周	并发、JVM 常识、MySQL、网络、Linux	多线程工具 + SQL 练习
3. 工程化与框架	6~8 周	Maven、JUnit、Spring、Spring Boot、MyBatis	单体 API 项目
4. 数据与中间件	6~8 周	Redis、消息队列、Docker、压测	项目上线
5. 分布式与面试	4~6 周	微服务、源码、算法、项目复盘	简历项目 + 博客
全职学习大约 45 个月，在职大约 79 个月。不要压缩阶段 1 和阶段 2，后面所有框架都建立在这上面。

阶段 1：语言基础
环境：JDK 21（或 25）LTS、IntelliJ IDEA、Git、Maven、命令行
语法与对象模型：类型、值传递、初始化顺序、重载与重写、多态
核心 API：String、ArrayList、HashMap、HashSet、Comparator、Stream、Optional、java.time
异常、泛型、IO、注解与反射（理解即可）
产出：控制台图书管理、日志文件统计（按行读、Top N、异常行跳过）
过关标准：能解释 HashMap 扩容、为什么 String 不可变、try-with-resources 关闭顺序、equals/hashCode 契约。

阶段 2：进阶基础
并发：线程生命周期、synchronized、volatile、wait/notify、线程池 7 参数、ConcurrentHashMap、CompletableFuture
JVM：内存区域、对象创建、GC 分代、类加载、会用 jps/jstack/jmap 看问题
MySQL：SQL、索引与 B+ 树、事务与隔离级别、MVCC、锁、explain
网络：TCP 三次握手、HTTP/HTTPS、常见状态码、REST
Linux：常用命令、看日志、定位端口和进程
过关标准：能写一个线程池任务、能看懂 explain、能说清一次 HTTP 请求从建立连接到返回的过程。

阶段 3：工程化与框架
Maven 依赖管理、JUnit 5、Mockito、SLF4J + Logback
Spring：IoC/DI、Bean 生命周期、AOP、事务传播
Spring MVC：参数绑定、校验、全局异常、拦截器
MyBatis / MyBatis-Plus：映射、动态 SQL、分页
Spring Boot 3.x：自动配置、配置文件、Profile、Actuator
产出：一个单体 API 项目，包含用户、登录（JWT）、权限、CRUD、分页、文件上传、Excel 导入导出、统一异常和日志。

过关标准：画出一个请求从 Controller → Service → Mapper → MySQL 的完整链路，并说清每层为什么这么分。

阶段 4：数据与中间件
Redis：五种数据结构、缓存穿透/击穿/雪崩、分布式锁、过期策略
消息队列：Kafka 或 RocketMQ，理解可靠投递、幂等、顺序
Docker：Dockerfile、docker compose，把项目部署到云服务器
压测：JMeter 或 wrk，能看 QPS、RT、错误率
产出：选一个项目做深，比如短链服务（缓存 + 统计 + 限流）或秒杀（库存 + 幂等 + 压测）。一个完整上线、有压测报告的项目，胜过三个半成品。

阶段 5：分布式与面试
Spring Cloud Alibaba：Nacos、Gateway、OpenFeign、Sentinel
分布式事务、链路追踪（理解场景即可，不必手写）
源码：Spring Bean 创建流程、MyBatis 执行流程、JDK 集合
算法：LeetCode Hot 100，至少 150 题
面试：项目难点、技术选型、故障排查，结合八股而不是背八股
三个递进项目
项目	用到什么	练什么
日志分析器	IO、集合、并发	大文件流式处理、Top N、命令行参数
单体 API（博客/待办/商城）	Spring Boot、MySQL、Redis、JWT	分层、事务、缓存、权限、部署
短链或秒杀	Redis、MQ、Docker、压测	高并发、幂等、限流、性能分析
避坑
只看视频不敲代码：每个知识点至少写一个能跑的例子。
过早学微服务：单体都跑不顺，微服务只会让你多背几个组件名。
收藏党：收藏 20 套教程，不如跟完 1 套 + 官方文档。
只学框架不补基础：SQL、并发、网络才是排查问题的底气。
不做部署：项目只在本地跑过，等于没做过。
背八股脱离项目：面试官追问两层就露馅。