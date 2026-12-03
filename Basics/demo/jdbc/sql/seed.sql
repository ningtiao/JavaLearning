-- =============================================================
-- 测试数据 —— 对应文档第 6 节开头列出的那份数据
--
-- 用法：
--   mysql -u root -p < sql/seed.sql
--
-- 数据设计上刻意埋了几个点：
--   carol 的 age 是 NULL   → 演示 COUNT/AVG/NOT IN 的 NULL 行为
--   dave  的 status 是 0   → 演示 WHERE 与 HAVING 的配合
--   grace 没有任何订单     → 演示 LEFT JOIN 与 INNER JOIN 的区别
-- =============================================================

USE java_basics;

DELETE FROM orders;
DELETE FROM users;
ALTER TABLE users  AUTO_INCREMENT = 1;
ALTER TABLE orders AUTO_INCREMENT = 1;

INSERT INTO users (username, password, nickname, age,  balance, city,   status, created_at) VALUES
  ('alice', 'hash_x', '爱丽丝',   28, 1000.00, '北京', 1, '2026-11-01 09:00:00'),
  ('bob',   'hash_y', '鲍勃',     35,  250.50, '上海', 1, '2026-11-02 10:30:00'),
  ('carol', 'hash_z', '卡罗尔', NULL,    0.00, '北京', 1, '2026-11-03 14:20:00'),
  ('dave',  'hash_w', '戴夫',     42, 5000.00, '深圳', 0, '2026-11-05 08:15:00'),
  ('erin',  'hash_v', '艾琳',     28,  320.00, '上海', 1, '2026-11-08 19:45:00'),
  ('frank', 'hash_u', '弗兰克',   31,   80.00, '北京', 1, '2026-11-12 11:05:00'),
  ('grace', 'hash_t', '格蕾丝',   25,   10.00, '杭州', 1, '2026-11-15 16:00:00');

INSERT INTO orders (order_no, user_id, amount, status, paid_at, created_at) VALUES
  ('NO20261101001', 1,  199.00, 'PAID',      '2026-11-01 09:30:00', '2026-11-01 09:10:00'),
  ('NO20261101002', 1,   59.90, 'PAID',      '2026-11-01 10:00:00', '2026-11-01 09:50:00'),
  ('NO20261102001', 2, 1299.00, 'PAID',      '2026-11-02 11:00:00', '2026-11-02 10:40:00'),
  ('NO20261103001', 3,   88.00, 'CREATED',   NULL,                  '2026-11-03 14:30:00'),
  ('NO20261105001', 4, 2599.00, 'CANCELLED', NULL,                  '2026-11-05 08:20:00'),
  ('NO20261108001', 5,   45.50, 'PAID',      '2026-11-08 20:00:00', '2026-11-08 19:50:00'),
  ('NO20261108002', 5,  320.00, 'CREATED',   NULL,                  '2026-11-08 20:10:00'),
  ('NO20261112001', 6,   76.00, 'PAID',      '2026-11-12 11:30:00', '2026-11-12 11:10:00'),
  ('NO20261112002', 1,  450.00, 'CREATED',   NULL,                  '2026-11-12 12:00:00');

-- 验证：应该是 7 个用户、9 笔订单
SELECT
  (SELECT COUNT(*) FROM users)  AS 用户数,
  (SELECT COUNT(*) FROM orders) AS 订单数,
  (SELECT COUNT(age) FROM users) AS 填了年龄的人数,
  (SELECT SUM(balance) FROM users) AS 总余额;
