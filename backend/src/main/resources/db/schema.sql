-- 人生大事服务管理系统 · 数据库结构（DDL）
-- MySQL 8.0
--
-- 内容：8 张业务表 + 业务索引 + 3 个业务视图。不含任何业务数据与账号。
-- 用法：
--   mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS life_event_service DEFAULT CHARACTER SET utf8mb4 DEFAULT COLLATE utf8mb4_0900_ai_ci;"
--   mysql -u root -p life_event_service < backend/src/main/resources/db/schema.sql
--   mysql -u root -p life_event_service < backend/src/main/resources/db/seed-minimal.sql
--
-- schema-version: 1
-- 结构变更时必须：① 本文件 schema-version +1；② 同步 CHANGELOG.md；③ 同步维护方持有的完整脚本（含业务数据）。
-- 详见 docs/adr/0001-版本控制与发布策略.md。
--
-- 本文件同时被后端集成测试用作建表脚本（support/TestDatabase），因此必须能在空库上完整执行。

-- 1. 员工表
CREATE TABLE staff (
  staff_id INT PRIMARY KEY AUTO_INCREMENT COMMENT '员工编号',
  username VARCHAR(50) NOT NULL UNIQUE COMMENT '登录账号',
  password_hash VARCHAR(128) NOT NULL COMMENT '密码哈希值',
  staff_name VARCHAR(50) NOT NULL COMMENT '员工姓名',
  gender ENUM('男', '女') NOT NULL COMMENT '性别',
  phone VARCHAR(20) NOT NULL COMMENT '联系电话',
  role ENUM('admin', 'receptionist', 'finance') NOT NULL COMMENT '角色',
  status ENUM('active', 'disabled') NOT NULL DEFAULT 'active' COMMENT '账号状态',
  hire_date DATE NOT NULL COMMENT '入职日期',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间'
) ENGINE=InnoDB COMMENT='员工账号表';

-- 2. 家属表
CREATE TABLE family (
  family_id INT PRIMARY KEY AUTO_INCREMENT COMMENT '家属编号',
  family_name VARCHAR(50) NOT NULL COMMENT '家属姓名',
  gender ENUM('男', '女') NOT NULL COMMENT '性别',
  phone VARCHAR(20) NOT NULL COMMENT '联系电话',
  id_card VARCHAR(30) NOT NULL UNIQUE COMMENT '证件号码',
  address VARCHAR(200) NOT NULL COMMENT '联系地址',
  remark VARCHAR(255) NULL COMMENT '备注',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '登记时间'
) ENGINE=InnoDB COMMENT='家属信息表';

-- 3. 逝者表
CREATE TABLE deceased (
  deceased_id INT PRIMARY KEY AUTO_INCREMENT COMMENT '逝者编号',
  family_id INT NOT NULL COMMENT '家属编号',
  deceased_name VARCHAR(50) NOT NULL COMMENT '逝者姓名',
  gender ENUM('男', '女') NOT NULL COMMENT '性别',
  id_card VARCHAR(30) NOT NULL UNIQUE COMMENT '证件号码',
  birth_date DATE NOT NULL COMMENT '出生日期',
  death_date DATE NOT NULL COMMENT '离世日期',
  relation_to_family VARCHAR(30) NOT NULL COMMENT '与家属关系',
  epitaph VARCHAR(500) NULL COMMENT '碑文内容',
  burial_type ENUM('单穴', '双穴', '家庭穴') NOT NULL DEFAULT '单穴' COMMENT '安葬规格',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '建档时间',
  CONSTRAINT fk_deceased_family
    FOREIGN KEY (family_id) REFERENCES family(family_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT chk_deceased_date CHECK (death_date >= birth_date)
) ENGINE=InnoDB COMMENT='逝者档案表';

-- 4. 墓区表
CREATE TABLE grave_area (
  area_id INT PRIMARY KEY AUTO_INCREMENT COMMENT '墓区编号',
  area_code VARCHAR(30) NOT NULL UNIQUE COMMENT '墓区编码',
  area_name VARCHAR(50) NOT NULL COMMENT '墓区名称',
  area_size DECIMAL(10,2) NOT NULL COMMENT '墓区面积',
  base_price DECIMAL(10,2) NOT NULL COMMENT '基础价格',
  environment_desc VARCHAR(255) NULL COMMENT '环境说明',
  status ENUM('active', 'disabled') NOT NULL DEFAULT 'active' COMMENT '启用状态',
  CONSTRAINT chk_area_size CHECK (area_size > 0),
  CONSTRAINT chk_area_price CHECK (base_price >= 0)
) ENGINE=InnoDB COMMENT='墓地区域表';

-- 5. 墓穴表
CREATE TABLE grave (
  grave_id INT PRIMARY KEY AUTO_INCREMENT COMMENT '墓穴编号',
  area_id INT NOT NULL COMMENT '墓区编号',
  grave_code VARCHAR(30) NOT NULL UNIQUE COMMENT '墓穴编码',
  location_desc VARCHAR(100) NOT NULL COMMENT '位置描述',
  grave_size DECIMAL(8,2) NOT NULL COMMENT '墓穴面积',
  status ENUM('empty', 'rented', 'expired', 'maintenance') NOT NULL DEFAULT 'empty' COMMENT '墓穴状态',
  rent_price DECIMAL(10,2) NOT NULL COMMENT '租赁单价',
  max_years INT NOT NULL DEFAULT 20 COMMENT '最长使用年限',
  remark VARCHAR(255) NULL COMMENT '备注',
  CONSTRAINT fk_grave_area
    FOREIGN KEY (area_id) REFERENCES grave_area(area_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT chk_grave_size CHECK (grave_size > 0),
  CONSTRAINT chk_grave_price CHECK (rent_price >= 0),
  CONSTRAINT chk_grave_years CHECK (max_years > 0)
) ENGINE=InnoDB COMMENT='墓穴资源表';

-- 6. 租赁记录表
CREATE TABLE rent_record (
  rent_id INT PRIMARY KEY AUTO_INCREMENT COMMENT '租赁编号',
  family_id INT NOT NULL COMMENT '家属编号',
  deceased_id INT NOT NULL UNIQUE COMMENT '逝者编号',
  grave_id INT NOT NULL COMMENT '墓穴编号',
  staff_id INT NOT NULL COMMENT '经办员工编号',
  start_date DATE NOT NULL COMMENT '租赁开始日期',
  expire_date DATE NOT NULL COMMENT '租赁到期日期',
  total_amount DECIMAL(10,2) NOT NULL COMMENT '订单总金额',
  rent_status ENUM('active', 'expired', 'cancelled') NOT NULL DEFAULT 'active' COMMENT '租赁状态',
  active_grave_id INT GENERATED ALWAYS AS (CASE WHEN rent_status = 'active' THEN grave_id ELSE NULL END) STORED COMMENT '有效租赁墓穴唯一校验字段',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  UNIQUE KEY uk_rent_active_grave (active_grave_id),
  CONSTRAINT fk_rent_family
    FOREIGN KEY (family_id) REFERENCES family(family_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT fk_rent_deceased
    FOREIGN KEY (deceased_id) REFERENCES deceased(deceased_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  -- 注意：本外键刻意不使用 ON UPDATE CASCADE，与主脚本保持一致。
  -- grave_id 被下方 STORED 生成列 active_grave_id 引用，MySQL 禁止「被生成列引用的列」
  -- 上挂可级联更新的外键，否则整条建表语句报 1215 Cannot add foreign key constraint。
  CONSTRAINT fk_rent_grave
    FOREIGN KEY (grave_id) REFERENCES grave(grave_id)
    ON DELETE RESTRICT,
  CONSTRAINT fk_rent_staff
    FOREIGN KEY (staff_id) REFERENCES staff(staff_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT chk_rent_date CHECK (expire_date > start_date),
  CONSTRAINT chk_rent_amount CHECK (total_amount >= 0)
) ENGINE=InnoDB COMMENT='安葬租赁记录表';

-- 7. 缴费记录表
CREATE TABLE payment (
  payment_id INT PRIMARY KEY AUTO_INCREMENT COMMENT '缴费编号',
  rent_id INT NOT NULL COMMENT '租赁编号',
  staff_id INT NOT NULL COMMENT '收款员工编号',
  pay_type ENUM('租赁费', '管理费', '续费', '其他') NOT NULL COMMENT '缴费类型',
  pay_method ENUM('现金', '银行卡', '微信', '支付宝', '转账') NOT NULL COMMENT '缴费方式',
  pay_amount DECIMAL(10,2) NOT NULL COMMENT '缴费金额',
  pay_time DATETIME NOT NULL COMMENT '缴费时间',
  invoice_no VARCHAR(50) NOT NULL UNIQUE COMMENT '票据编号',
  remark VARCHAR(255) NULL COMMENT '备注',
  CONSTRAINT fk_payment_rent
    FOREIGN KEY (rent_id) REFERENCES rent_record(rent_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT fk_payment_staff
    FOREIGN KEY (staff_id) REFERENCES staff(staff_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT chk_pay_amount CHECK (pay_amount > 0)
) ENGINE=InnoDB COMMENT='缴费记录表';

-- 8. 祭扫预约表
CREATE TABLE sacrifice_book (
  book_id INT PRIMARY KEY AUTO_INCREMENT COMMENT '预约编号',
  family_id INT NOT NULL COMMENT '家属编号',
  grave_id INT NOT NULL COMMENT '墓穴编号',
  staff_id INT NOT NULL COMMENT '登记员工编号',
  book_time DATETIME NOT NULL COMMENT '预约祭扫时间',
  visitor_count INT NOT NULL COMMENT '到场人数',
  special_need VARCHAR(255) NULL COMMENT '特殊需求',
  checkin_status ENUM('booked', 'checked_in', 'cancelled') NOT NULL DEFAULT 'booked' COMMENT '核销状态',
  checkin_time DATETIME NULL COMMENT '核销时间',
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP COMMENT '创建时间',
  CONSTRAINT fk_book_family
    FOREIGN KEY (family_id) REFERENCES family(family_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT fk_book_grave
    FOREIGN KEY (grave_id) REFERENCES grave(grave_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT fk_book_staff
    FOREIGN KEY (staff_id) REFERENCES staff(staff_id)
    ON UPDATE CASCADE ON DELETE RESTRICT,
  CONSTRAINT chk_book_visitors CHECK (visitor_count > 0)
) ENGINE=InnoDB COMMENT='祭扫预约表';

-- 业务索引
CREATE INDEX idx_grave_status ON grave(status);
CREATE INDEX idx_rent_expire ON rent_record(expire_date, rent_status);
CREATE INDEX idx_pay_time ON payment(pay_time);
CREATE INDEX idx_book_time ON sacrifice_book(book_time);

-- 视图 1：空置墓穴
CREATE VIEW v_empty_grave AS
SELECT
  g.grave_id,
  g.grave_code,
  ga.area_name,
  g.location_desc,
  g.grave_size,
  g.rent_price,
  g.max_years
FROM grave g
JOIN grave_area ga ON g.area_id = ga.area_id
WHERE g.status = 'empty'
  AND ga.status = 'active';

-- 视图 2：租期即将到期或已到期订单
CREATE VIEW v_rent_expire AS
SELECT
  rr.rent_id,
  f.family_name,
  f.phone,
  d.deceased_name,
  g.grave_code,
  rr.start_date,
  rr.expire_date,
  rr.rent_status,
  DATEDIFF(rr.expire_date, CURDATE()) AS days_to_expire
FROM rent_record rr
JOIN family f ON rr.family_id = f.family_id
JOIN deceased d ON rr.deceased_id = d.deceased_id
JOIN grave g ON rr.grave_id = g.grave_id
WHERE rr.rent_status = 'active'
  AND rr.expire_date <= DATE_ADD(CURDATE(), INTERVAL 90 DAY);

-- 视图 3：月度收入统计
CREATE VIEW v_month_income AS
SELECT
  DATE_FORMAT(pay_time, '%Y-%m') AS income_month,
  pay_type,
  COUNT(*) AS payment_count,
  SUM(pay_amount) AS total_income
FROM payment
GROUP BY DATE_FORMAT(pay_time, '%Y-%m'), pay_type;
