package com.example.alarm.handler;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.AlarmType;
import com.example.alarm.model.ProcessResult;
import com.example.alarm.repository.AlarmRecordRepository;
import com.example.alarm.validator.DuplicateValidator;
import org.springframework.stereotype.Component;

/**
 * 告警恢复策略：更新 MySQL 告警为 RECOVERED + 自动关单 + 清除 Redis 防重标记
 */
@Component
public class RecoveryAlarmHandler implements AlarmHandler {

    private final AlarmRecordRepository alarmRecordRepository;
    private final DuplicateValidator duplicateValidator;

    public RecoveryAlarmHandler(AlarmRecordRepository alarmRecordRepository,
                                DuplicateValidator duplicateValidator) {
        this.alarmRecordRepository = alarmRecordRepository;
        this.duplicateValidator = duplicateValidator;
    }

    @Override
    public AlarmType supportType() {
        return AlarmType.RECOVERY;
    }

    @Override
    public ProcessResult handle(AlarmEvent event) {
        int updated = alarmRecordRepository.markAlarmRecovered(event.getDeviceId(), event.getAlarmCode());
        duplicateValidator.clearDedup(event.getDeviceId(), event.getAlarmCode());

        String action = String.format(
                "设备[%s]告警[%s]已恢复(当前值=%s) -> ①更新MySQL告警表(%d条改为RECOVERED) ②清除Redis防重Key",
                event.getDeviceId(), event.getAlarmCode(), event.getMetricValue(), updated
        );
        return ProcessResult.success("RecoveryAlarmHandler", action);
    }
}
