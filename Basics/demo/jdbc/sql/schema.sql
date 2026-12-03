-- =============================================================
-- Java 基础之 MySQL 与 JDBC —— 建库建表脚本
-- 对应文档第 2～5 节
--
-- 用法：
--   mysql -u root -p < sql/schema.sql
--
-- 这个脚本只会创建 java_basics 库，不会碰你已有的任何库。
-- 可以反复执行（所有语句都带 IF NOT EXISTS / DROP IF EXISTS）。
-- =============================================================

CREATE DATABASE IF NOT EXISTS java_basics
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_0900_ai_ci;

USE java_basics;

-- 为了可重复执行，先删后建。注意：这会清掉 demo 数据。
DROP TABLE IF EXISTS orders;
DROP TABLE IF EXISTS users;

-- -------------------------------------------------------------
-- 用户表
--   nickname / age / city 允许 NULL，专门用来演示 NULL 的各种坑
--   balance 用 DECIMAL 而不是 DOUBLE（文档 4.2）
--   created_at / updated_at 用 DATETIME 而不是 TIMESTAMP（文档 4.4）
-- -------------------------------------------------------------
CREATE TABLE users (
  id          BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键',
  username    VARCHAR(50)   NOT NULL                COMMENT '登录名，唯一',
  password    VARCHAR(100)  NOT NULL                COMMENT '密码哈希，不存明文',
  nickname    VARCHAR(50)       NULL                COMMENT '昵称，可为空',
  age         INT               NULL                COMMENT '年龄，可为空',
  balance     DECIMAL(12,2) NOT NULL DEFAULT 0.00   COMMENT '余额',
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

-- -------------------------------------------------------------
-- 订单表
--   故意不建外键，只建索引（文档 5.3 说明了原因）
--   paid_at 允许 NULL，表示还没支付
-- -------------------------------------------------------------
CREATE TABLE orders (
  id          BIGINT        NOT NULL AUTO_INCREMENT,
  order_no    VARCHAR(32)   NOT NULL              COMMENT '业务单号',
  user_id     BIGINT        NOT NULL              COMMENT '下单用户',
  amount      DECIMAL(12,2) NOT NULL              COMMENT '金额',
  status      VARCHAR(16)   NOT NULL DEFAULT 'CREATED'
                                                  COMMENT 'CREATED / PAID / CANCELLED',
  paid_at     DATETIME          NULL              COMMENT '支付时间，未付为 NULL',
  created_at  DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
  PRIMARY KEY (id),
  UNIQUE KEY uk_order_no (order_no),
  KEY idx_user_created (user_id, created_at)
) ENGINE = InnoDB
  DEFAULT CHARSET = utf8mb4
  COMMENT = '订单表';

-- 验证
SELECT '建表完成' AS msg;
SHOW TABLES;
