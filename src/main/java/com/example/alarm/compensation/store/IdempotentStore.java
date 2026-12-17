package com.example.alarm.compensation.store;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 真实 MySQL 幂等表仓储（操作表 t_idempotent_record，依赖 UNIQUE KEY uk_biz_id 作为最终防重底线）
 */
@Repository
public class IdempotentStore {

    private final JdbcTemplate jdbcTemplate;

    public IdempotentStore(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public boolean isProcessed(String bizId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM t_idempotent_record WHERE biz_id = ?",
                Integer.class,
                bizId
        );
        return count != null && count > 0;
    }

    /**
     * 写入幂等记录（需与核心业务扣库存在同一事务内提交，靠 UNIQUE KEY uk_biz_id 防止任何极端并发下的重复写入）
     */
    public void markProcessed(String bizId) {
        jdbcTemplate.update("INSERT INTO t_idempotent_record (biz_id) VALUES (?)", bizId);
    }

    public void clearAll() {
        jdbcTemplate.execute("TRUNCATE TABLE t_idempotent_record");
    }
}
