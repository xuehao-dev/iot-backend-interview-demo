package com.example.alarm.batch.repository;

import com.example.alarm.batch.model.DeviceAssetRecord;
import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.List;

/**
 * 真实 MySQL 批量入库仓储（操作表 t_device_asset）
 *
 * 关键性能点：
 * 配合 JDBC URL 中的 rewriteBatchedStatements=true，MySQL 驱动会把 batchUpdate 合并为单条多值 INSERT：
 *   INSERT INTO t_device_asset (batch_no, row_index, device_code, workshop_code) VALUES (...),(...),...
 * 1 批 2000 条只需 1 次网络往返，100 万条数据可在数秒级完成真实落库！
 */
@Repository
public class DeviceAssetRepository {

    private static final String BATCH_INSERT_SQL =
            "INSERT INTO t_device_asset (batch_no, row_index, device_code, workshop_code) VALUES (?, ?, ?, ?)";

    private final JdbcTemplate jdbcTemplate;

    public DeviceAssetRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void batchInsert(int batchNo, List<DeviceAssetRecord> records) {
        if (records == null || records.isEmpty()) {
            return;
        }
        jdbcTemplate.batchUpdate(BATCH_INSERT_SQL, new BatchPreparedStatementSetter() {
            @Override
            public void setValues(PreparedStatement ps, int i) throws SQLException {
                DeviceAssetRecord r = records.get(i);
                ps.setInt(1, batchNo);
                ps.setInt(2, r.getRowIndex());
                ps.setString(3, r.getDeviceCode());
                ps.setString(4, r.getWorkshopCode());
            }

            @Override
            public int getBatchSize() {
                return records.size();
            }
        });
    }

    public int countAll() {
        Integer count = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM t_device_asset", Integer.class);
        return count == null ? 0 : count;
    }

    public int countByBatchNo(int batchNo) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM t_device_asset WHERE batch_no = ?",
                Integer.class,
                batchNo
        );
        return count == null ? 0 : count;
    }

    public void truncate() {
        jdbcTemplate.execute("TRUNCATE TABLE t_device_asset");
    }
}
