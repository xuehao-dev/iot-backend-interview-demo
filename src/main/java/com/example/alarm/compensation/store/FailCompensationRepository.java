package com.example.alarm.compensation.store;

import com.example.alarm.compensation.model.CompensationStatus;
import com.example.alarm.compensation.model.FailCompensationRecord;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Repository;

import java.util.List;

/**
 * 真实 MySQL 失败补偿表仓储（操作表 t_fail_compensation）
 */
@Repository
public class FailCompensationRepository {

    private static final RowMapper<FailCompensationRecord> ROW_MAPPER = (rs, rowNum) -> {
        FailCompensationRecord record = new FailCompensationRecord(
                rs.getString("biz_id"),
                rs.getString("payload_json"),
                rs.getString("fail_reason"),
                rs.getInt("max_retry"),
                rs.getLong("next_retry_time")
        );
        record.setStatus(CompensationStatus.valueOf(rs.getString("status")));
        record.setRetryCount(rs.getInt("retry_count"));
        return record;
    };

    private final JdbcTemplate jdbcTemplate;

    public FailCompensationRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    /**
     * 持久化失败请求（依赖 UNIQUE KEY uk_comp_biz_id 幂等写入，不重复插多条）
     */
    public void saveOrUpdatePending(String bizId, String payloadJson, String failReason,
                                    int maxRetry, long nextRetryTime) {
        jdbcTemplate.update(
                "INSERT INTO t_fail_compensation (biz_id, payload_json, fail_reason, status, retry_count, max_retry, next_retry_time) " +
                        "VALUES (?, ?, ?, 'PENDING', 0, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE payload_json = VALUES(payload_json), fail_reason = VALUES(fail_reason), " +
                        "status = 'PENDING', next_retry_time = VALUES(next_retry_time)",
                bizId, payloadJson, failReason, maxRetry, nextRetryTime
        );
    }

    /**
     * 扫描到期且待重试的失败记录（命中联合索引 idx_status_next_retry(status, next_retry_time)）
     */
    public List<FailCompensationRecord> findDuePendingRecords(long now) {
        return jdbcTemplate.query(
                "SELECT biz_id, payload_json, fail_reason, status, retry_count, max_retry, next_retry_time " +
                        "FROM t_fail_compensation " +
                        "WHERE status = 'PENDING' AND next_retry_time <= ? " +
                        "ORDER BY next_retry_time ASC LIMIT 100",
                ROW_MAPPER,
                now
        );
    }

    public void updateRecord(FailCompensationRecord record) {
        jdbcTemplate.update(
                "UPDATE t_fail_compensation SET status = ?, retry_count = ?, next_retry_time = ?, fail_reason = ? " +
                        "WHERE biz_id = ?",
                record.getStatus().name(),
                record.getRetryCount(),
                record.getNextRetryTime(),
                record.getFailReason(),
                record.getBizId()
        );
    }

    public FailCompensationRecord findByBizId(String bizId) {
        List<FailCompensationRecord> list = jdbcTemplate.query(
                "SELECT biz_id, payload_json, fail_reason, status, retry_count, max_retry, next_retry_time " +
                        "FROM t_fail_compensation WHERE biz_id = ?",
                ROW_MAPPER,
                bizId
        );
        return list.isEmpty() ? null : list.get(0);
    }

    public List<FailCompensationRecord> findAll() {
        return jdbcTemplate.query(
                "SELECT biz_id, payload_json, fail_reason, status, retry_count, max_retry, next_retry_time " +
                        "FROM t_fail_compensation ORDER BY id DESC",
                ROW_MAPPER
        );
    }

    public void clearAll() {
        jdbcTemplate.execute("TRUNCATE TABLE t_fail_compensation");
    }
}
