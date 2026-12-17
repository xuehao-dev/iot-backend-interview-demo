package com.example.alarm;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.AlarmType;
import com.example.alarm.model.ProcessResult;
import com.example.alarm.repository.AlarmRecordRepository;
import com.example.alarm.service.AlarmProcessService;
import com.example.alarm.validator.DuplicateValidator;
import com.example.alarm.validator.MaintenanceValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "demo.runner.enabled=false")
class AlarmProcessServiceTest {

    @Autowired
    private AlarmProcessService alarmProcessService;

    @Autowired
    private DuplicateValidator duplicateValidator;

    @Autowired
    private MaintenanceValidator maintenanceValidator;

    @Autowired
    private AlarmRecordRepository alarmRecordRepository;

    @BeforeEach
    void setUp() {
        duplicateValidator.clearAll();
        alarmRecordRepository.clearAll();
        maintenanceValidator.markMaintenance("COMP-002");
    }

    @Test
    void shouldRejectWhenParamInvalid() {
        AlarmEvent invalid = new AlarmEvent("", "OVER_TEMP", AlarmType.CRITICAL, 95.0, System.currentTimeMillis());
        ProcessResult result = alarmProcessService.process(invalid);

        assertFalse(result.isHandled());
        assertEquals("ParamValidator", result.getStage());
    }

    @Test
    void shouldRejectWhenDeviceInRedisMaintenanceSet() {
        AlarmEvent event = new AlarmEvent("COMP-002", "OVER_TEMP", AlarmType.CRITICAL, 95.0, System.currentTimeMillis());
        ProcessResult result = alarmProcessService.process(event);

        assertFalse(result.isHandled());
        assertEquals("MaintenanceValidator", result.getStage());
        assertEquals(0, alarmRecordRepository.countByStatus("COMP-002", "OVER_TEMP", "OPEN"));
    }

    @Test
    void shouldPersistToMysqlAndSuppressDuplicateInRedisThenRecover() {
        long now = System.currentTimeMillis();

        // 1. 首次严重告警 -> 写入真实 MySQL t_alarm_record (OPEN)
        ProcessResult first = alarmProcessService.process(
                new AlarmEvent("COMP-001", "OVER_TEMP", AlarmType.CRITICAL, 95.5, now));
        assertTrue(first.isHandled());
        assertEquals("CriticalAlarmHandler", first.getStage());
        assertEquals(1, alarmRecordRepository.countByStatus("COMP-001", "OVER_TEMP", "OPEN"));

        // 2. 5 分钟内重复上报 -> 命中真实 Redis SET NX EX 被收敛拦截，MySQL 仍只有 1 条
        ProcessResult duplicate = alarmProcessService.process(
                new AlarmEvent("COMP-001", "OVER_TEMP", AlarmType.CRITICAL, 96.0, now + 5_000));
        assertFalse(duplicate.isHandled());
        assertEquals("DuplicateValidator", duplicate.getStage());
        assertEquals(1, alarmRecordRepository.countByStatus("COMP-001", "OVER_TEMP", "OPEN"));

        // 3. 收到恢复消息 -> MySQL 更新为 RECOVERED + 清理 Redis 防重 Key
        ProcessResult recovery = alarmProcessService.process(
                new AlarmEvent("COMP-001", "OVER_TEMP", AlarmType.RECOVERY, 42.0, now + 20_000));
        assertTrue(recovery.isHandled());
        assertEquals("RecoveryAlarmHandler", recovery.getStage());
        assertEquals(0, alarmRecordRepository.countByStatus("COMP-001", "OVER_TEMP", "OPEN"));
        assertEquals(1, alarmRecordRepository.countByStatus("COMP-001", "OVER_TEMP", "RECOVERED"));

        // 4. 恢复后再次故障 -> 可正常重新触发并新写入 1 条 OPEN 记录
        ProcessResult afterRecovery = alarmProcessService.process(
                new AlarmEvent("COMP-001", "OVER_TEMP", AlarmType.CRITICAL, 94.0, now + 40_000));
        assertTrue(afterRecovery.isHandled());
        assertEquals("CriticalAlarmHandler", afterRecovery.getStage());
        assertEquals(1, alarmRecordRepository.countByStatus("COMP-001", "OVER_TEMP", "OPEN"));
    }

    @Test
    void shouldRouteNormalAlarmToNormalHandlerAndPersistToMysql() {
        AlarmEvent event = new AlarmEvent("COMP-003", "VIBRATION_WARN", AlarmType.NORMAL, 6.5, System.currentTimeMillis());
        ProcessResult result = alarmProcessService.process(event);

        assertTrue(result.isHandled());
        assertEquals("NormalAlarmHandler", result.getStage());
        assertEquals(1, alarmRecordRepository.countByStatus("COMP-003", "VIBRATION_WARN", "OPEN"));
    }
}
