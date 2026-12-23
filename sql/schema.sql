-- 校园班车订票管理系统 — 数据库建表脚本（MySQL 8.0.16+）
-- 严格对齐《系统分析.md》：7 张表、7 个外键（全 ON DELETE RESTRICT）、CHECK 约束、生成列、软删除

CREATE DATABASE IF NOT EXISTS campus_bus
    DEFAULT CHARACTER SET utf8mb4
    COLLATE utf8mb4_0900_ai_ci;

USE campus_bus;

SET NAMES utf8mb4;
SET time_zone = '+08:00';

-- 按外键依赖逆序清理，支持幂等重导入
DROP TABLE IF EXISTS ticket_order;
DROP TABLE IF EXISTS schedule_seat;
DROP TABLE IF EXISTS schedule;
DROP TABLE IF EXISTS route_stop;
DROP TABLE IF EXISTS route;
DROP TABLE IF EXISTS passenger;
DROP TABLE IF EXISTS admin;

-- 1. 管理员表（admin）
CREATE TABLE admin (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    username      VARCHAR(32)  NOT NULL COMMENT '登录账号',
    password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码哈希',
    real_name     VARCHAR(32)  NOT NULL COMMENT '真实姓名',
    phone         VARCHAR(20)  NOT NULL COMMENT '联系电话',
    is_deleted    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删/1已删',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_admin_username (username),
    CONSTRAINT chk_admin_deleted CHECK (is_deleted IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='管理员';

-- 2. 乘客表（passenger）
CREATE TABLE passenger (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    student_no    VARCHAR(32)  NOT NULL COMMENT '学号/工号',
    password_hash VARCHAR(100) NOT NULL COMMENT 'BCrypt 密码哈希',
    name          VARCHAR(32)  NOT NULL COMMENT '真实姓名',
    gender        TINYINT      NOT NULL DEFAULT 0 COMMENT '性别：0未知/1男/2女',
    phone         VARCHAR(20)  NOT NULL COMMENT '手机号',
    email         VARCHAR(64)  NULL COMMENT 'QQ邮箱',
    identity_type VARCHAR(16)  NOT NULL DEFAULT 'STUDENT' COMMENT '身份：STUDENT/STAFF',
    is_deleted    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删/1已删',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_passenger_student_no (student_no),
    UNIQUE KEY uk_passenger_phone (phone),
    UNIQUE KEY uk_passenger_email (email),
    CONSTRAINT chk_passenger_gender CHECK (gender IN (0, 1, 2)),
    CONSTRAINT chk_passenger_identity CHECK (identity_type IN ('STUDENT', 'STAFF')),
    CONSTRAINT chk_passenger_deleted CHECK (is_deleted IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='乘客';

-- 3. 线路表（route）
CREATE TABLE route (
    id            BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    route_code    VARCHAR(20)  NOT NULL COMMENT '线路编码（如 R001）',
    route_name    VARCHAR(64)  NOT NULL COMMENT '线路名称',
    origin_campus VARCHAR(32)  NOT NULL COMMENT '起点校区',
    dest_campus   VARCHAR(32)  NOT NULL COMMENT '终点校区',
    duration_min  INT          NOT NULL COMMENT '预计车程（分钟）',
    base_price    DECIMAL(8,2) NOT NULL DEFAULT 0.00 COMMENT '参考票价',
    status        TINYINT      NOT NULL DEFAULT 0 COMMENT '状态：0停用/草稿，1启用',
    is_deleted    TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删/1已删',
    created_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_route_code (route_code),
    CONSTRAINT chk_route_duration CHECK (duration_min > 0),
    CONSTRAINT chk_route_price CHECK (base_price >= 0),
    CONSTRAINT chk_route_status CHECK (status IN (0, 1)),
    CONSTRAINT chk_route_deleted CHECK (is_deleted IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='线路';

-- 4. 途经站点表（route_stop）
CREATE TABLE route_stop (
    id                BIGINT        NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    route_id          BIGINT        NOT NULL COMMENT '所属线路ID',
    stop_order        INT           NOT NULL COMMENT '顺序号（1起递增）',
    stop_name         VARCHAR(64)   NOT NULL COMMENT '站点名称',
    stop_type         VARCHAR(16)   NOT NULL DEFAULT 'WAYPOINT' COMMENT '站点类型：START/WAYPOINT/END',
    longitude         DECIMAL(10,6) NOT NULL COMMENT 'GCJ-02 经度',
    latitude          DECIMAL(10,6) NOT NULL COMMENT 'GCJ-02 纬度',
    arrive_offset_min INT           NOT NULL DEFAULT 0 COMMENT '发车后预计分钟数',
    boarding_tip      VARCHAR(120)  NULL COMMENT '候车点提示',
    is_deleted        TINYINT       NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删/1已删',
    created_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at        DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    KEY idx_route_stop_order (route_id, is_deleted, stop_order),
    CONSTRAINT fk_route_stop_route FOREIGN KEY (route_id) REFERENCES route (id) ON DELETE RESTRICT,
    CONSTRAINT chk_stop_order CHECK (stop_order > 0),
    CONSTRAINT chk_stop_type CHECK (stop_type IN ('START', 'WAYPOINT', 'END')),
    CONSTRAINT chk_stop_lng CHECK (longitude BETWEEN -180 AND 180),
    CONSTRAINT chk_stop_lat CHECK (latitude BETWEEN -90 AND 90),
    CONSTRAINT chk_stop_offset CHECK (arrive_offset_min >= 0),
    CONSTRAINT chk_stop_deleted CHECK (is_deleted IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='途经站点';

-- 5. 班次表（schedule）
CREATE TABLE schedule (
    id              BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    route_id        BIGINT       NOT NULL COMMENT '所属线路ID',
    bus_plate       VARCHAR(16)  NOT NULL COMMENT '车牌号',
    depart_date     DATE         NOT NULL COMMENT '发车日期',
    depart_time     TIME         NOT NULL COMMENT '发车时刻',
    price           DECIMAL(8,2) NOT NULL DEFAULT 0.00 COMMENT '班次票价',
    total_seats     INT          NOT NULL COMMENT '总座位数（4的倍数）',
    remaining_seats INT          NOT NULL COMMENT '余票数',
    status          VARCHAR(16)  NOT NULL DEFAULT 'OPEN' COMMENT '状态：OPEN/CLOSED/CANCELLED',
    is_deleted      TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删/1已删',
    active_slot     TINYINT      GENERATED ALWAYS AS (IF(is_deleted = 0, 1, NULL)) STORED COMMENT '有效占位生成列，软删后置NULL以支持重新排班',
    created_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at      DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_bus_depart (bus_plate, depart_date, depart_time, active_slot),
    KEY idx_schedule_query (is_deleted, status, depart_date, route_id),
    CONSTRAINT fk_schedule_route FOREIGN KEY (route_id) REFERENCES route (id) ON DELETE RESTRICT,
    CONSTRAINT chk_schedule_price CHECK (price >= 0),
    CONSTRAINT chk_schedule_total_seats CHECK (total_seats > 0 AND total_seats % 4 = 0),
    CONSTRAINT chk_schedule_remaining_seats CHECK (remaining_seats >= 0 AND remaining_seats <= total_seats),
    CONSTRAINT chk_schedule_status CHECK (status IN ('OPEN', 'CLOSED', 'CANCELLED')),
    CONSTRAINT chk_schedule_deleted CHECK (is_deleted IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='班次';

-- 6. 班次座位表（schedule_seat）
CREATE TABLE schedule_seat (
    id          BIGINT      NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    schedule_id BIGINT      NOT NULL COMMENT '所属班次ID',
    seat_no     VARCHAR(8)  NOT NULL COMMENT '座位号（如 01A-01D）',
    seat_row    INT         NOT NULL COMMENT '排号',
    seat_col    VARCHAR(4)  NOT NULL COMMENT '列位：A/B左，C/D右',
    seat_status VARCHAR(16) NOT NULL DEFAULT 'AVAILABLE' COMMENT '状态：AVAILABLE/LOCKED',
    is_deleted  TINYINT     NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删/1已删',
    created_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at  DATETIME    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_schedule_seat (schedule_id, seat_no),
    CONSTRAINT fk_schedule_seat_schedule FOREIGN KEY (schedule_id) REFERENCES schedule (id) ON DELETE RESTRICT,
    CONSTRAINT chk_seat_row CHECK (seat_row > 0),
    CONSTRAINT chk_seat_col CHECK (seat_col IN ('A', 'B', 'C', 'D')),
    CONSTRAINT chk_seat_status CHECK (seat_status IN ('AVAILABLE', 'LOCKED')),
    CONSTRAINT chk_seat_deleted CHECK (is_deleted IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='班次座位';

-- 7. 订票记录表（ticket_order）
CREATE TABLE ticket_order (
    id                BIGINT       NOT NULL AUTO_INCREMENT COMMENT '主键ID',
    order_no          VARCHAR(32)  NOT NULL COMMENT '订单号（BT+yyyyMMddHHmmss+6位随机字符）',
    passenger_id      BIGINT       NOT NULL COMMENT '乘客ID',
    schedule_id       BIGINT       NOT NULL COMMENT '班次ID',
    seat_id           BIGINT       NOT NULL COMMENT '座位ID',
    amount            DECIMAL(8,2) NOT NULL DEFAULT 0.00 COMMENT '成交票价快照',
    order_status      VARCHAR(20)  NOT NULL DEFAULT 'BOOKED' COMMENT '状态：BOOKED/REFUND_PENDING/REFUNDED/REFUND_REJECTED',
    active_flag       TINYINT      NULL DEFAULT 1 COMMENT '有效占位：仅REFUNDED置NULL',
    refund_reason     VARCHAR(200) NULL COMMENT '退票申请理由',
    refund_applied_at DATETIME     NULL COMMENT '退票申请时间',
    reviewed_by       BIGINT       NULL COMMENT '审批管理员ID',
    review_remark     VARCHAR(200) NULL COMMENT '审批意见',
    reviewed_at       DATETIME     NULL COMMENT '审批时间',
    is_deleted        TINYINT      NOT NULL DEFAULT 0 COMMENT '逻辑删除：0未删/1已删',
    created_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
    updated_at        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP COMMENT '更新时间',
    PRIMARY KEY (id),
    UNIQUE KEY uk_order_no (order_no),
    UNIQUE KEY uk_active_booking (schedule_id, passenger_id, active_flag),
    KEY idx_order_status (is_deleted, order_status, created_at),
    CONSTRAINT fk_order_passenger FOREIGN KEY (passenger_id) REFERENCES passenger (id) ON DELETE RESTRICT,
    CONSTRAINT fk_order_schedule FOREIGN KEY (schedule_id) REFERENCES schedule (id) ON DELETE RESTRICT,
    CONSTRAINT fk_order_seat FOREIGN KEY (seat_id) REFERENCES schedule_seat (id) ON DELETE RESTRICT,
    CONSTRAINT fk_order_admin FOREIGN KEY (reviewed_by) REFERENCES admin (id) ON DELETE RESTRICT,
    CONSTRAINT chk_order_amount CHECK (amount >= 0),
    CONSTRAINT chk_order_status CHECK (order_status IN ('BOOKED', 'REFUND_PENDING', 'REFUNDED', 'REFUND_REJECTED')),
    CONSTRAINT chk_order_active_flag CHECK (active_flag IS NULL OR active_flag = 1),
    CONSTRAINT chk_order_deleted CHECK (is_deleted IN (0, 1))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci COMMENT='订票记录';
