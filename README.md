[English](README_EN.md) | 简体中文

# 人生大事服务管理系统

[![CI](https://github.com/fengyuan404/life_event_service/actions/workflows/verify.yml/badge.svg?branch=main)](https://github.com/fengyuan404/life_event_service/actions/workflows/verify.yml)
[![tests](https://img.shields.io/endpoint?url=https%3A%2F%2Fraw.githubusercontent.com%2Ffengyuan404%2Flife_event_service%2Fbadges%2Ftests.json&style=flat-square)](https://github.com/fengyuan404/life_event_service/actions/workflows/verify.yml)
![Java 17](https://img.shields.io/badge/Java-17-f89820?style=flat-square&logo=openjdk&logoColor=white)
![Spring Boot 3.3](https://img.shields.io/badge/Spring%20Boot-3.3-6DB33F?style=flat-square&logo=springboot&logoColor=white)
![Vue 3.5](https://img.shields.io/badge/Vue-3.5-42B883?style=flat-square&logo=vuedotjs&logoColor=white)
![MySQL 8](https://img.shields.io/badge/MySQL-8.0-4479A1?style=flat-square&logo=mysql&logoColor=white)
[![License: MIT](https://img.shields.io/badge/License-MIT-f5b32b?style=flat-square)](LICENSE)

> 以墓穴为管理单元，串联家属与逝者档案、安葬租赁、缴费登记与祭扫预约的业务管理台。

**殡葬服务机构后台管理系统**——前后端分离全栈工程（Vue 3 + Element Plus ｜ Spring Boot 3 + MyBatis-Plus + MySQL 8），覆盖从资源建账、业务办理到收费与后续服务的完整闭环，按管理员 / 接待员 / 财务三级角色分权使用。

## 为什么做它

我国老年人口规模大、老龄化速度快（《"十四五"国家老龄事业发展和养老服务体系规划》）。人口结构变化使面向老年群体及其家庭的服务需求从照护延伸至临终关怀与身后事务，服务链条末端正在形成新的供给方向。殡葬服务是其中管理颗粒度最细、合规要求最明确的环节：墓穴占用状态、租赁年限、收费票据、祭扫安排，任何一处缺少系统支撑，都会直接影响账目准确性与服务可追溯性。

这个项目就是把这段业务搬进系统：**把墓穴视为受约束的资源、把租赁与缴费视为可追溯的账目、把祭扫预约视为有状态的服务凭证**，用统一的权限模型与校验规则管理全流程。

行业与政策依据：

- [国务院《"十四五"国家老龄事业发展和养老服务体系规划》（国发〔2021〕35 号）](https://www.gov.cn/zhengce/content/2022-02/21/content_5674844.htm)
- [国务院办公厅《关于发展银发经济增进老年人福祉的意见》（国办发〔2024〕1 号）](https://www.gov.cn/zhengce/zhengceku/202401/content_6926088.htm)
- [《殡葬管理条例》（国务院令第 824 号，2025 年 12 月 12 日公布，2026 年 3 月 30 日施行）](https://www.gov.cn/gongbao/2026/issue_12506/202601/content_7055203.html)，殡葬服务由民政部门主管

## 功能

**家属与逝者档案**

- 家属建档、检索、编辑与分页；与逝者档案建立关联，形成家族维度的档案视图
- 逝者档案维护碑文、安葬规格、亲属关系等要素，支持按姓名 / 家属 / 证件检索
- 存在逝者档案的家属禁止物理删除，历史数据不被破坏

**墓区与墓穴资源**

- 墓区、墓穴两级资源建账，墓穴四种状态：空置 / 已租 / 到期 / 维护
- 空置墓穴池实时查询，办理租赁时按墓区、编码、价格直接选穴

**租赁与缴费**

- 关联家属、逝者、墓穴与经办人创建租赁订单，墓穴状态随订单自动流转
- 到期提醒按 90 天阈值筛出即将到期与已到期的生效订单
- 缴费登记关联租赁订单，票据编号唯一；按缴费类型与方式汇总，月度营收走势进看板

**祭扫预约**

- 预约登记、现场核销、取消三态流转，状态机拒绝非法迁移（已核销不可再核销或取消）

**看板与权限**

- 统计看板：家属数、逝者数、空置墓穴数、生效租赁数、本月收入、待核销预约数与月度营收图表
- 三级角色分权：管理员全量、接待员管业务与档案（资源只读）、财务管收费与营收（租赁只读）

## 技术栈

| 层 | 选型 |
| --- | --- |
| 前端 | Vue 3.5 · Vite 6 · Element Plus · Pinia · Vue Router · Axios · ECharts |
| 后端 | Java 17 · Spring Boot 3.3 · MyBatis-Plus 3.5 · Lombok · Maven |
| 数据库 | MySQL 8.0（业务表结构含外键、CHECK、生成列与唯一约束，视图承载空置资源、到期提醒与月度营收口径） |
| 质量 | JUnit 5 + MockMvc（集成测试）· Vitest（单元测试）· test / build 双闸门 · GitHub Actions 远程复核 |
| 交付 | Spring Boot 可执行 jar + 前端静态产物；开发环境 Vite 代理联调 |

## 工程设计

- **契约先行**：全项目只有一种响应包裹 `{code, message, data}`，错误码与 HTTP 状态严格对应（400/401/403/404/405/500）；列表接口统一 `keyword` + `page` + `size`，契约由测试逐条断言，而非靠人记
- **权限集中判定**：三角色 × 全量端点的访问矩阵在拦截器一处判定，前端菜单与路由守卫由同一份角色表派生，两端不会各说各话；任何权限改动必须附带越权反例
- **异常收敛**：业务异常、数据约束、请求解析、路由与方法错误分类映射到明确状态码；500 只记日志、不外泄堆栈与数据库细节，错误响应体有断言兜底
- **可回归**：后端集成测试走黑盒口径（HTTP 入、响应与落库状态出），运行在独立测试库上、逐用例事务回滚、不依赖种子数据；前端覆盖登录态持久化与路由守卫
- **闸门前置**：本地 test 与 build 全绿才允许合入，CI 只做远程复核；界面类改动才需要人工抽查，接口行为由测试负责
- **版本可控**：语义化版本单一来源于后端构建文件，发布脚本同步前端版本并创建 annotated tag；`GET /api/version` 让运行中的实例自证版本
- **决策与变更留痕**：重大选型写入 ADR（如版本与发布策略），版本差异写入 CHANGELOG，提交信息由仓库内钩子校验
- **结构单一来源**：数据库结构以 `db/schema.sql` 为唯一来源，部署与集成测试共用同一份 DDL（测试库在执行后由用例自建数据并回滚），结构带 schema 版本标记，变更需同步版本号与 CHANGELOG

## 快速开始

前置条件：JDK 17+、Maven 3.6+、Node.js 18+、MySQL 8.0。

```bash
# 1. 初始化数据库（结构 + 最小初始账号）
mysql -u root -p -e "CREATE DATABASE IF NOT EXISTS life_event_service DEFAULT CHARACTER SET utf8mb4 DEFAULT COLLATE utf8mb4_0900_ai_ci;"
mysql -u root -p life_event_service < backend/src/main/resources/db/schema.sql
mysql -u root -p life_event_service < backend/src/main/resources/db/seed-minimal.sql

# 2. 后端：http://localhost:8080
cd backend && mvn spring-boot:run

# 3. 前端：http://localhost:5173
cd frontend && npm install && npm run dev

# 4. 闸门
cd backend && mvn test
cd frontend && npm test && npm run build
```

初始化完成后数据库只有表结构与一个管理员账号，口令在 `seed-minimal.sql` 中为占位值，**使用前请修改**；
业务数据为空，需登录后按「墓区 → 墓穴 → 家属 → 逝者 → 租赁 → 缴费」的顺序录入。

数据库连接默认 `root` / `123456`，可用 `DB_USERNAME`、`DB_PASSWORD` 环境变量覆盖，或修改 `backend/src/main/resources/application.yml`。开发环境下前端已将 `/api` 代理至后端 8080 端口。

## 文档

- [CHANGELOG.md](CHANGELOG.md) —— 版本变更记录
- [docs/adr/0001-版本控制与发布策略.md](docs/adr/0001-版本控制与发布策略.md) —— 版本与发布决策

## License

[MIT](LICENSE)
