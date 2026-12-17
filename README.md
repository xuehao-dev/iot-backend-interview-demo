# Java 后端三大核心面试点实战演示（真实 MySQL + Redis + Redisson）

基于 **Spring Boot 2.7 + Java 8 + MySQL 5.7/8.0 + Redis + Redisson**，围绕工业物联网设备运维平台的 **3 个高频后端技术难点** 编写了真实落库、可直接单步调试的代码，并**按面试点拆分为独立分支**。

---

## 环境前置条件

- JDK 8+、Maven 3.6+
- MySQL（默认 `127.0.0.1:3306`，`root / 123456`，启动前创建空库 `iot_interview_demo`，表结构由 `schema.sql` 自动初始化）
- Redis（默认 `127.0.0.1:6379`，无密码）

```sql
CREATE DATABASE IF NOT EXISTS iot_interview_demo DEFAULT CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;
```

---

## 分支导览（按面试点独立切分支）

| 分支名 | 对应面试点 | 真实中间件与核心技术要点 |
| :--- | :--- | :--- |
| `main` | 全部 3 个面试点汇总 | 包含全部代码、5 张真实 MySQL 表与 11 个集成测试 |
| `feat/alarm-chain-strategy` | **面试点 1：告警校验与策略路由** | Spring `@Order` + `List` 责任链（真实 Redis 检修名单 Set + `SET NX EX` 5 分钟防重收敛）+ `EnumMap` 策略路由写入真实 MySQL `t_alarm_record` |
| `feat/async-idempotent-compensation` | **面试点 2：异步幂等与失败补偿** | 真实 **Redisson 分布式锁**（WatchDog 自动续期）防并发 + MySQL `t_idempotent_record` 唯一索引防重投 + MySQL `t_spare_part_stock` 事务扣库存 + MySQL `t_fail_compensation` 联合索引扫描重放与超限转 `DEAD` |
| `feat/parallel-batch-tx` | **面试点 3：100w 数据并行批处理与大事务拆分** | `CompletableFuture` + 自定义有界线程池（`CallerRunsPolicy` 背压，线程数小于 HikariCP 连接池上限）+ **MyBatis（`DeviceAssetMapper` + XML `<foreach>` 批量插入）** + 真实 Spring `TransactionTemplate` 编程式事务向 MySQL 写入 100 万条数据并验证脏批次 InnoDB 精准回滚 |

---

## 核心代码阅读顺序

1. **模块一（`com.example.alarm`）**：`AlarmProcessService` → `validator/`（真实 Redis）→ `handler/` + `AlarmRecordRepository`（真实 MySQL）
2. **模块二（`com.example.alarm.compensation`）**：`AsyncWorkOrderConsumer` → `RedissonDistributedLock`（真实 Redisson）→ `IdempotentStore` / `FailCompensationRepository` / `DownstreamWorkOrderClient`（真实 MySQL）→ `CompensationReplayJob`
3. **模块三（`com.example.alarm.batch`）**：`BatchThreadPoolConfig` → `ParallelBatchImportService`（真实 Spring `TransactionTemplate`）→ `DeviceAssetMapper` + `mapper/DeviceAssetMapper.xml`（MyBatis 批量插入）

---

## 快速运行

```bash
# 运行全部 11 个真实 MySQL + Redis + Redisson 集成测试（包含向 MySQL 真实写入 100 万条数据）
mvn test

# 启动项目，控制台自动演示三个模块，同时开放 HTTP 接口调试
mvn spring-boot:run
```
