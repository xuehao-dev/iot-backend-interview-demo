package com.example.alarm.repository;

import com.example.alarm.model.AlarmEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

/**
 * 模块一真实 MySQL 持久化：操作表 t_alarm_record
 */
@Repository
public class AlarmRecordRepository {

    private final JdbcTemplate jdbcTemplate;

    public AlarmRecordRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void insertOpenAlarm(AlarmEvent event, String actionDesc) {
        jdbcTemplate.update(
                "INSERT INTO t_alarm_record (device_id, alarm_code, alarm_type, metric_value, status, action_desc) " +
                        "VALUES (?, ?, ?, ?, 'OPEN', ?)",
                event.getDeviceId(),
                event.getAlarmCode(),
                event.getAlarmType().name(),
                event.getMetricValue(),
                actionDesc
        );
    }

    public int markAlarmRecovered(String deviceId, String alarmCode) {
        return jdbcTemplate.update(
                "UPDATE t_alarm_record SET status = 'RECOVERED' " +
                        "WHERE device_id = ? AND alarm_code = ? AND status = 'OPEN'",
                deviceId,
                alarmCode
        );
    }

    public int countByStatus(String deviceId, String alarmCode, String status) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM t_alarm_record WHERE device_id = ? AND alarm_code = ? AND status = ?",
                Integer.class,
                deviceId,
                alarmCode,
                status
        );
        return count == null ? 0 : count;
    }

    public void clearAll() {
        jdbcTemplate.execute("TRUNCATE TABLE t_alarm_record");
    }
}
