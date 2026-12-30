# 基于Agent的大学生工作台系统的设计与实现

Design and Implementation of an Agent-Based Workbench System for College Students

本科毕业设计，已进入开发阶段。查看[开发任务与验证进度](TASKS.md)或[课题规划](docs/01-课题规划.md)。

学生可以说：“我想在四周内准备好竞赛作品，周三晚上有社团活动。”Agent 查询竞赛时间与个人日程，给出分阶段计划，学生调整并确认后写入日程。系统持续跟踪进度，主动提醒关键节点，并支持归档最终成果。

## 研究范围

- 学生端：社团活动登记、个人日程管理、学业路线规划、竞赛申报提醒、科研与实践成果归档、学习进度跟踪预警。
- 管理端：维护竞赛、社团和活动资源，管理权限，查询授权范围内的审计记录。
- Agent：理解自然语言、拆解目标、调用受控工具、核验结果，结合轻量任务与提醒引擎主动跟进。

## 技术路线与工程状态

目标架构为前后端分离，建议采用 Vue 3 + TypeScript、Java 21 + Spring Boot 3。后端接入大语言模型，通过提示工程与工具调用框架组织任务，使用 MySQL 保存业务与提醒数据。

后端已接入 Spring Security 会话与 G01 本人查询。运行时使用 MySQL，版本化表结构由 Flyway 管理，H2 仅供测试。实际验证状态见 [TASKS.md](TASKS.md)。

## 本地验收

使用 JDK 21、Maven 3.9 和 Node 22.12+。在项目根目录执行 `mvn -pl backend verify`，默认测试库为内存 H2。前端目前只有依赖清单，使用 `npm --prefix frontend install` 核对依赖。

真实库验证时，先准备独立空库和限定该库的账号，设置 `TEST_DB_URL`（MySQL JDBC URL）、`TEST_DB_USER`、`TEST_DB_PASSWORD`。只可使用专用测试库，测试会创建演示账号。连续执行两次 `mvn -pl backend verify`，核对第二次启动未重复迁移和覆盖偏好。不要将测试库用作应用库。

本地应用使用另一空库，设置 `DB_URL`、`DB_USERNAME`、`DB_PASSWORD`。需要演示账号时，另外设置 `DEMO_STUDENT_A`、`DEMO_STUDENT_B`、`DEMO_ADMIN` 三个不同的密码，运行 `mvn -f backend/pom.xml spring-boot:run -Dspring-boot.run.profiles=demo`。账号依次为 `student-a`、`student-b`、`club-admin`（仅 `club:1`）。已有同名账号不会被重置。非演示环境不启用 `demo`。

会话接口统一前缀 `/api/v1`，同源请求保留会话 Cookie：

1. `GET /csrf` 获取 `headerName` 和 `token`，后续写操作用这对值设置请求头。
2. `POST /session` 用表单字段 `username`、`password` 登录，成功返回 204。登录后重新取 CSRF 令牌。
3. `GET /me` 查询本人信息及授权；拥有本人权限的学生可 `GET /me/preferences`。
4. `DELETE /session` 退出后返回 204；再查本人信息应返回 401。

## 文档入口

从[设计文档索引](docs/README.md)查看研究与架构设计。准备开发时，按[页面与交互](docs/13-页面结构与Agent交互.md)、[后端模块与接口](docs/14-后端模块与接口概要.md)、[里程碑与验收](docs/15-开发里程碑与验收.md)核对首版范围。
