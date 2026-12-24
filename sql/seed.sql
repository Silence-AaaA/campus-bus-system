-- 校园班车订票管理系统 — 初始化种子数据（MySQL 8.0.16+）
-- 演示账号：
--   管理员：admin / admin123，dispatch01 / admin123
--   乘客  ：20240001 / 123456，20240002 / 123456，20240003 / 123456，T10001 / 123456
-- 坐标系统一使用 GCJ-02（适配高德公开瓦片）

USE campus_bus;

SET NAMES utf8mb4;
SET time_zone = '+08:00';

-- 清空旧数据（幂等重导入）
SET FOREIGN_KEY_CHECKS = 0;
TRUNCATE TABLE ticket_order;
TRUNCATE TABLE schedule_seat;
TRUNCATE TABLE schedule;
TRUNCATE TABLE route_stop;
TRUNCATE TABLE route;
TRUNCATE TABLE passenger;
TRUNCATE TABLE admin;
SET FOREIGN_KEY_CHECKS = 1;

-- 1. 预置管理员（密码：admin123，BCrypt 密文）
INSERT INTO admin (id, username, password_hash, real_name, phone) VALUES
(1, 'admin',      '$2a$10$wubyY/nvzCLAKO6H6H8DAeI1I8E3Ps2iKdmGdOJIiq3/kIl23UWNm', '张明远', '13800000001'),
(2, 'dispatch01', '$2a$10$wubyY/nvzCLAKO6H6H8DAeI1I8E3Ps2iKdmGdOJIiq3/kIl23UWNm', '李静',   '13800000002');

-- 2. 预置乘客（密码：123456，BCrypt 密文）
INSERT INTO passenger (id, student_no, password_hash, name, gender, phone, identity_type) VALUES
(1, '20240001', '$2a$10$/gYDXtvkaIY0htPbMVPnFeQnTp6O7oBfju6zCnUk47glqw7DI6E.O', '陈思远', 1, '13911110001', 'STUDENT'),
(2, '20240002', '$2a$10$/gYDXtvkaIY0htPbMVPnFeQnTp6O7oBfju6zCnUk47glqw7DI6E.O', '林若溪', 2, '13911110002', 'STUDENT'),
(3, '20240003', '$2a$10$/gYDXtvkaIY0htPbMVPnFeQnTp6O7oBfju6zCnUk47glqw7DI6E.O', '周子航', 1, '13911110003', 'STUDENT'),
(4, 'T10001',   '$2a$10$/gYDXtvkaIY0htPbMVPnFeQnTp6O7oBfju6zCnUk47glqw7DI6E.O', '王建国', 1, '13911110004', 'STAFF');

-- 3. 线路（河南科技学院 华兰大道655号 校内西校区 ↔ 东校区接驳 + 草稿线 R004）
INSERT INTO route (id, route_code, route_name, origin_campus, dest_campus, duration_min, base_price, status) VALUES
(1, 'R001', '西校区西南门—东校区弘德楼线',   '西校区西南门', '东校区弘德楼',   12, 1.00, 1),
(2, 'R002', '东校区弘德楼—西校区西南门线',   '东校区弘德楼', '西校区西南门',   12, 1.00, 1),
(3, 'R003', '东校区明德苑—西校区校医院线',   '东校区明德苑', '西校区校医院',   15, 0.00, 1),
(4, 'R004', '西区综合训练馆—东校区网球场线', '综合训练馆',   '东校区网球场',   14, 1.00, 0);

-- 4. 途经站点（GCJ-02 坐标系，由高德 z=17 卫星与路网实图逐点精确核定）
-- R001 西校区西南门 -> 东校区弘德楼
INSERT INTO route_stop (route_id, stop_order, stop_name, stop_type, longitude, latitude, arrive_offset_min, boarding_tip) VALUES
(1, 1, '西校区西南门',   'START',    113.931350, 35.279950, 0,  '西南门入内右侧候车点（北邻校医院）'),
(1, 2, '西校区零号楼',   'WAYPOINT', 113.936100, 35.282150, 4,  '零号楼北侧学苑路停靠点'),
(1, 3, '西校区图书馆',   'WAYPOINT', 113.941820, 35.278480, 8,  '图书馆北侧未来大道停靠点'),
(1, 4, '东校区弘德楼',   'END',      113.945950, 35.277220, 12, '新东校区信息工程学院/弘德楼落客区');

-- R002 东校区弘德楼 -> 西校区西南门
INSERT INTO route_stop (route_id, stop_order, stop_name, stop_type, longitude, latitude, arrive_offset_min, boarding_tip) VALUES
(2, 1, '东校区弘德楼',   'START',    113.945950, 35.277220, 0,  '新东校区信息工程学院/弘德楼发车位'),
(2, 2, '西校区食品学院', 'WAYPOINT', 113.943520, 35.278250, 4,  '食品学院东侧创新路口停靠点'),
(2, 3, '西校区综合训练馆','WAYPOINT', 113.937700, 35.279280, 8, '综合训练馆东侧勤俭路停靠点'),
(2, 4, '西校区西南门',   'END',      113.931350, 35.279950, 12, '西南门内侧落客区');

-- R003 东校区明德苑 -> 西校区校医院（0元免费校内接驳）
INSERT INTO route_stop (route_id, stop_order, stop_name, stop_type, longitude, latitude, arrive_offset_min, boarding_tip) VALUES
(3, 1, '东校区明德苑',   'START',    113.950150, 35.280480, 0,  '新东校区明德苑公寓候车亭'),
(3, 2, '西校区食品学院', 'WAYPOINT', 113.943520, 35.278250, 6,  '过东明大道红绿灯后食品学院停靠点'),
(3, 3, '西校区第一餐厅', 'WAYPOINT', 113.936680, 35.280620, 11, '第一学生餐厅门口停靠点'),
(3, 4, '西校区校医院',   'END',      113.931420, 35.280480, 15, '西南门北侧校医院门口落客区');

-- 5. 动态日期班次（基于 CURDATE() / DATE_ADD()，remaining_seats 末尾自动校准）
INSERT INTO schedule (id, route_id, bus_plate, depart_date, depart_time, price, total_seats, remaining_seats, status) VALUES
-- 正常可售班次
(1, 1, '豫G·C1001', DATE_ADD(CURDATE(), INTERVAL 1 DAY), '08:00:00', 1.00, 40, 40, 'OPEN'),
(2, 1, '豫G·C1002', DATE_ADD(CURDATE(), INTERVAL 1 DAY), '14:00:00', 1.00, 32, 32, 'OPEN'),
-- 跨午夜预计到站演示（23:50 + 12 分钟 = 次日 00:02）
(3, 1, '豫G·C1003', DATE_ADD(CURDATE(), INTERVAL 1 DAY), '23:50:00', 1.00, 20, 20, 'OPEN'),
(4, 2, '豫G·C2001', DATE_ADD(CURDATE(), INTERVAL 1 DAY), '17:30:00', 1.00, 44, 44, 'OPEN'),
-- 0 元免费班次演示
(5, 3, '豫G·C3001', DATE_ADD(CURDATE(), INTERVAL 2 DAY), '09:00:00', 0.00, 20, 20, 'OPEN'),
-- 超过 15 分钟截止线演示（当日 00:10 发车，大厅置灰 canBook=false）
(6, 1, '豫G·C1006', CURDATE(),                           '00:10:00', 1.00, 20, 20, 'OPEN'),
-- 已取消但含存量有效订单演示（不受 15 分钟限制仍可退票）
(7, 2, '豫G·C2002', DATE_ADD(CURDATE(), INTERVAL 2 DAY), '10:00:00', 1.00, 20, 20, 'CANCELLED'),
-- 停售班次（仅管理端可见）
(8, 2, '豫G·C2003', DATE_ADD(CURDATE(), INTERVAL 2 DAY), '15:00:00', 1.00, 20, 20, 'CLOSED'),
-- 0 订单班次（供管理端软删重排演示）
(9, 3, '豫G·C3002', DATE_ADD(CURDATE(), INTERVAL 3 DAY), '11:00:00', 0.00, 20, 20, 'OPEN');

-- 5.1 补充未来一周常规动态排班（CURDATE() ~ CURDATE()+6，基于运行当天自动生成）
-- 说明：仅排布在 3 条已启用线路上，显式跳过与上方 1~9 号演示班次重合的槽位，避免唯一键冲突与早八演示断言干扰
INSERT INTO schedule (route_id, bus_plate, depart_date, depart_time, price, total_seats, remaining_seats, status)
VALUES
-- 当天（CURDATE()）日间与晚间常规班次（避开 id=6 的 00:10 截止演示班次）
(1, '豫G·C1011', CURDATE(), '11:30:00', 1.00, 32, 32, 'OPEN'),
(1, '豫G·C1012', CURDATE(), '14:00:00', 1.00, 40, 40, 'OPEN'),
(1, '豫G·C1013', CURDATE(), '17:30:00', 1.00, 44, 44, 'OPEN'),
(1, '豫G·C1014', CURDATE(), '20:30:00', 1.00, 32, 32, 'OPEN'),
(2, '豫G·C2011', CURDATE(), '12:10:00', 1.00, 32, 32, 'OPEN'),
(2, '豫G·C2012', CURDATE(), '16:00:00', 1.00, 40, 40, 'OPEN'),
(2, '豫G·C2013', CURDATE(), '18:10:00', 1.00, 44, 44, 'OPEN'),
(2, '豫G·C2014', CURDATE(), '21:00:00', 1.00, 20, 20, 'OPEN'),
(3, '豫G·C3011', CURDATE(), '13:30:00', 0.00, 20, 20, 'OPEN'),
(3, '豫G·C3012', CURDATE(), '19:00:00', 0.00, 32, 32, 'OPEN');

INSERT INTO schedule (route_id, bus_plate, depart_date, depart_time, price, total_seats, remaining_seats, status)
WITH RECURSIVE days(d) AS (
    SELECT 1
    UNION ALL
    SELECT d + 1 FROM days WHERE d < 6
)
SELECT
    tpl.route_id,
    tpl.bus_plate,
    DATE_ADD(CURDATE(), INTERVAL days.d DAY) AS depart_date,
    tpl.depart_time,
    tpl.price,
    tpl.total_seats,
    tpl.total_seats AS remaining_seats,
    'OPEN' AS status
FROM days
CROSS JOIN (
    -- R001 西校区西南门 -> 东校区弘德楼（1.00 元）
    SELECT 1 AS route_id, '豫G·C1001' AS bus_plate, TIME('08:00:00') AS depart_time, 1.00 AS price, 40 AS total_seats
    UNION ALL SELECT 1, '豫G·C1002', TIME('10:30:00'), 1.00, 32
    UNION ALL SELECT 1, '豫G·C1004', TIME('14:00:00'), 1.00, 40
    UNION ALL SELECT 1, '豫G·C1005', TIME('17:30:00'), 1.00, 44
    UNION ALL SELECT 1, '豫G·C1007', TIME('20:30:00'), 1.00, 32
    -- R002 东校区弘德楼 -> 西校区西南门（1.00 元）
    UNION ALL SELECT 2, '豫G·C2001', TIME('08:30:00'), 1.00, 40
    UNION ALL SELECT 2, '豫G·C2004', TIME('12:00:00'), 1.00, 32
    UNION ALL SELECT 2, '豫G·C2005', TIME('16:00:00'), 1.00, 40
    UNION ALL SELECT 2, '豫G·C2006', TIME('18:10:00'), 1.00, 44
    UNION ALL SELECT 2, '豫G·C2007', TIME('21:00:00'), 1.00, 20
    -- R003 东校区明德苑 -> 西校区校医院（0.00 元免费）
    UNION ALL SELECT 3, '豫G·C3001', TIME('09:00:00'), 0.00, 20
    UNION ALL SELECT 3, '豫G·C3003', TIME('13:30:00'), 0.00, 32
    UNION ALL SELECT 3, '豫G·C3004', TIME('19:00:00'), 0.00, 20
) tpl
WHERE NOT (days.d = 1 AND tpl.route_id = 1 AND tpl.depart_time IN (TIME('08:00:00'), TIME('14:00:00')))
  AND NOT (days.d = 2 AND tpl.route_id = 3 AND tpl.depart_time = TIME('09:00:00'))
ORDER BY days.d, tpl.route_id, tpl.depart_time;

-- 6. 自动生成全部班次的 2+2 座位（01A-01D ...）
INSERT INTO schedule_seat (schedule_id, seat_no, seat_row, seat_col, seat_status)
WITH RECURSIVE seq(n) AS (
    SELECT 1
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 44
)
SELECT
    s.id,
    CONCAT(LPAD(FLOOR((seq.n - 1) / 4) + 1, 2, '0'), ELT(((seq.n - 1) % 4) + 1, 'A', 'B', 'C', 'D')),
    FLOOR((seq.n - 1) / 4) + 1,
    ELT(((seq.n - 1) % 4) + 1, 'A', 'B', 'C', 'D'),
    'AVAILABLE'
FROM schedule s
JOIN seq ON seq.n <= s.total_seats
ORDER BY s.id, seq.n;

-- 7. 预置订单（覆盖全部 4 种状态：BOOKED / REFUND_PENDING / REFUNDED / REFUND_REJECTED）
-- 订单1：陈思远 -> S1 01A（BOOKED）
INSERT INTO ticket_order (order_no, passenger_id, schedule_id, seat_id, amount, order_status, active_flag, created_at)
SELECT 'BT20261222090001000001', 1, 1, id, 1.00, 'BOOKED', 1, DATE_SUB(NOW(), INTERVAL 3 HOUR)
FROM schedule_seat WHERE schedule_id = 1 AND seat_no = '01A';

-- 订单2：林若溪 -> S1 01B（REFUND_PENDING，待审退票）
INSERT INTO ticket_order (order_no, passenger_id, schedule_id, seat_id, amount, order_status, active_flag, refund_reason, refund_applied_at, created_at)
SELECT 'BT20261222091502000002', 2, 1, id, 1.00, 'REFUND_PENDING', 1, '临时调整实验课程安排，无法按时乘车', DATE_SUB(NOW(), INTERVAL 40 MINUTE), DATE_SUB(NOW(), INTERVAL 2 HOUR)
FROM schedule_seat WHERE schedule_id = 1 AND seat_no = '01B';

-- 订单3：周子航 -> S2 02A（REFUNDED，已退票，active_flag=NULL 可重订）
INSERT INTO ticket_order (order_no, passenger_id, schedule_id, seat_id, amount, order_status, active_flag, refund_reason, refund_applied_at, reviewed_by, review_remark, reviewed_at, created_at)
SELECT 'BT20261222083003000003', 3, 2, id, 1.00, 'REFUNDED', NULL, '已改为步行前往东校区弘德楼', DATE_SUB(NOW(), INTERVAL 90 MINUTE), 1, '审核通过，已释放座位并回补余票', DATE_SUB(NOW(), INTERVAL 60 MINUTE), DATE_SUB(NOW(), INTERVAL 5 HOUR)
FROM schedule_seat WHERE schedule_id = 2 AND seat_no = '02A';

-- 订单4：王建国 -> S4 01C（REFUND_REJECTED，驳回终态，座位保持锁定且 active_flag=1）
INSERT INTO ticket_order (order_no, passenger_id, schedule_id, seat_id, amount, order_status, active_flag, refund_reason, refund_applied_at, reviewed_by, review_remark, reviewed_at, created_at)
SELECT 'BT20261222084504000004', 4, 4, id, 1.00, 'REFUND_REJECTED', 1, '考虑改乘晚班车', DATE_SUB(NOW(), INTERVAL 80 MINUTE), 1, '该班次车位紧张且申请理由不充分，本次驳回', DATE_SUB(NOW(), INTERVAL 50 MINUTE), DATE_SUB(NOW(), INTERVAL 4 HOUR)
FROM schedule_seat WHERE schedule_id = 4 AND seat_no = '01C';

-- 订单5：陈思远 -> S7 已取消班次 01A（BOOKED，不受 15 分钟限制可申请退票）
INSERT INTO ticket_order (order_no, passenger_id, schedule_id, seat_id, amount, order_status, active_flag, created_at)
SELECT 'BT20261222092005000005', 1, 7, id, 1.00, 'BOOKED', 1, DATE_SUB(NOW(), INTERVAL 95 MINUTE)
FROM schedule_seat WHERE schedule_id = 7 AND seat_no = '01A';

-- 订单6：林若溪 -> S5 免费班次 01A（BOOKED，0.00 元）
INSERT INTO ticket_order (order_no, passenger_id, schedule_id, seat_id, amount, order_status, active_flag, created_at)
SELECT 'BT20261222093006000006', 2, 5, id, 0.00, 'BOOKED', 1, DATE_SUB(NOW(), INTERVAL 70 MINUTE)
FROM schedule_seat WHERE schedule_id = 5 AND seat_no = '01A';

-- 订单7：周子航 -> S1 02C（BOOKED）
INSERT INTO ticket_order (order_no, passenger_id, schedule_id, seat_id, amount, order_status, active_flag, created_at)
SELECT 'BT20261222094007000007', 3, 1, id, 1.00, 'BOOKED', 1, DATE_SUB(NOW(), INTERVAL 55 MINUTE)
FROM schedule_seat WHERE schedule_id = 1 AND seat_no = '02C';

-- 8. 确定性校准座位锁定状态与班次余票数
UPDATE schedule_seat ss
INNER JOIN ticket_order o
    ON ss.id = o.seat_id
   AND o.is_deleted = 0
   AND o.active_flag = 1
SET ss.seat_status = 'LOCKED'
WHERE ss.is_deleted = 0;

UPDATE schedule s
LEFT JOIN (
    SELECT schedule_id, COUNT(*) AS locked_count
    FROM ticket_order
    WHERE is_deleted = 0 AND active_flag = 1
    GROUP BY schedule_id
) agg ON s.id = agg.schedule_id
SET s.remaining_seats = s.total_seats - COALESCE(agg.locked_count, 0)
WHERE s.is_deleted = 0;
