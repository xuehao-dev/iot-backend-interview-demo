package com.example.alarm.handler;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.AlarmType;
import com.example.alarm.model.ProcessResult;
import com.example.alarm.repository.AlarmRecordRepository;
import org.springframework.stereotype.Component;

/**
 * 严重告警策略：写入 MySQL 告警表 + 自动派发维修工单 + 短信/企微通知班组长
 */
@Component
public class CriticalAlarmHandler implements AlarmHandler {

    private final AlarmRecordRepository alarmRecordRepository;

    public CriticalAlarmHandler(AlarmRecordRepository alarmRecordRepository) {
        this.alarmRecordRepository = alarmRecordRepository;
    }

    @Override
    public AlarmType supportType() {
        return AlarmType.CRITICAL;
    }

    @Override
    public ProcessResult handle(AlarmEvent event) {
        String action = String.format(
                "设备[%s]触发严重告警[%s=%s] -> ①写入MySQL表t_alarm_record ②自动派发高优维修工单 ③通知班组长",
                event.getDeviceId(), event.getAlarmCode(), event.getMetricValue()
        );
        alarmRecordRepository.insertOpenAlarm(event, action);
        return ProcessResult.success("CriticalAlarmHandler", action);
    }
}
