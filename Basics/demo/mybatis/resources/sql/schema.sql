-- H2 内存库建表 + 测试数据（MODE=MySQL，语法与 MySQL 基本一致）
-- 每个 demo 启动时由 MyBatisUtil 执行一次，可反复执行

drop table if exists t_user;
drop table if exists t_dept;

create table t_dept (
    id   bigint       primary key auto_increment,
    name varchar(50)  not null
);

create table t_user (
    id          bigint       primary key auto_increment,
    user_name   varchar(50)  not null,
    age         int,
    dept_id     bigint,
    create_time timestamp    default current_timestamp
);

insert into t_dept (id, name) values (1, '技术部'), (2, '市场部'), (3, '空置部门');

insert into t_user (id, user_name, age, dept_id) values
    (1, '张三',   20, 1),
    (2, '李四',   35, 1),
    (3, '王五',   16, 2),
    (4, '赵六',   65, 2),
    (5, '钱七',   42, null);
