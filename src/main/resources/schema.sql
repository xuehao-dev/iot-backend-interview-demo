-- ============================================================================
-- Java 后端三大核心面试点实战演示表结构（MySQL 5.7+ / 8.0+ 通用）
-- ============================================================================

-- 模块一：设备告警记录表
CREATE TABLE IF NOT EXISTS t_alarm_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    device_id VARCHAR(64) NOT NULL COMMENT '设备ID',
    alarm_code VARCHAR(64) NOT NULL COMMENT '告警编码',
    alarm_type VARCHAR(32) NOT NULL COMMENT '告警类型(CRITICAL/NORMAL/RECOVERY)',
    metric_value DOUBLE NULL COMMENT '触发时指标值',
    status VARCHAR(32) NOT NULL DEFAULT 'OPEN' COMMENT '状态(OPEN/RECOVERED)',
    action_desc VARCHAR(255) NULL COMMENT '策略处置动作说明',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_device_alarm_status (device_id, alarm_code, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备告警记录表';

-- 模块二：幂等去重表（靠 biz_id 唯一索引作为最终防重底线）
CREATE TABLE IF NOT EXISTS t_idempotent_record (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    biz_id VARCHAR(64) NOT NULL COMMENT '全局唯一业务标识',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_biz_id (biz_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='异步消费幂等记录表';

-- 模块二：失败补偿表（XXL-JOB 按联合索引 idx_status_next_retry 扫描重放）
CREATE TABLE IF NOT EXISTS t_fail_compensation (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    biz_id VARCHAR(64) NOT NULL COMMENT '全局唯一业务标识',
    payload_json TEXT NOT NULL COMMENT '原始请求报文JSON',
    fail_reason VARCHAR(512) NULL COMMENT '最后一次失败原因',
    status VARCHAR(32) NOT NULL COMMENT '状态(PENDING/SUCCESS/DEAD)',
    retry_count INT NOT NULL DEFAULT 0 COMMENT '已重试次数',
    max_retry INT NOT NULL DEFAULT 3 COMMENT '最大重试次数',
    next_retry_time BIGINT NOT NULL COMMENT '下次允许重放的毫秒时间戳',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_comp_biz_id (biz_id),
    KEY idx_status_next_retry (status, next_retry_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='异步失败补偿表';

-- 模块二：备件库存表（真实扣减库存，用于验证并发锁与幂等绝不重复扣减）
CREATE TABLE IF NOT EXISTS t_spare_part_stock (
    part_code VARCHAR(64) PRIMARY KEY COMMENT '备件编码',
    part_name VARCHAR(64) NOT NULL COMMENT '备件名称',
    stock INT NOT NULL COMMENT '当前剩余库存'
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='设备备件库存表';

-- 模块三：百万级设备台账批量导入表
CREATE TABLE IF NOT EXISTS t_device_asset (
    id BIGINT AUTO_INCREMENT PRIMARY KEY,
    batch_no INT NOT NULL COMMENT '所属批次号',
    row_index INT NOT NULL COMMENT '源数据行号',
    device_code VARCHAR(64) NOT NULL COMMENT '设备编码',
    workshop_code VARCHAR(32) NOT NULL COMMENT '所属车间编码',
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='百万级设备台账导入表';

-- 模块三进阶（1亿级）：大逻辑分片 + Checkpoint 断点续传表
-- 1亿条按每片 100w 拆成 100 个 Shard，支持多机分片并行（XXL-JOB 分片广播）与宕机精准断点续传
CREATE TABLE IF NOT EXISTS t_migration_shard (
    shard_id INT PRIMARY KEY COMMENT '逻辑分片编号(1..N)',
    start_id BIGINT NOT NULL COMMENT '分片起始主键ID(含)',
    end_id BIGINT NOT NULL COMMENT '分片结束主键ID(含)',
    cursor_id BIGINT NOT NULL COMMENT '当前已成功落库的游标ID(断点续传核心)',
    status VARCHAR(32) NOT NULL COMMENT '状态(INIT/RUNNING/DONE/FAILED)',
    committed_rows BIGINT NOT NULL DEFAULT 0 COMMENT '本分片已提交总行数',
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    KEY idx_status (status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='亿级数据迁移分片断点续传表';
