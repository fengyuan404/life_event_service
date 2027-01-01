-- 人生大事服务管理系统 · 最小初始数据
-- MySQL 8.0
--
-- 作用：仅创建一个管理员账号，使系统在空库环境下可以登录。
-- 业务数据（墓区、墓穴、家属、逝者、租赁、缴费、祭扫预约）不在此处提供，
-- 请在登录后通过界面按「墓区 → 墓穴 → 家属 → 逝者 → 租赁 → 缴费」的顺序录入。
--
-- 重要：口令为占位值，部署后请立即修改为实际口令，并停用不需要的内置账号。
--      当前版本口令以明文存于 staff.password_hash 并直接比对，切勿复用任何真实业务口令。

INSERT INTO staff (username, password_hash, staff_name, gender, phone, role, status, hire_date)
VALUES ('admin', 'change-me-before-use', '系统管理员', '男', '13800000000', 'admin', 'active', CURDATE());
