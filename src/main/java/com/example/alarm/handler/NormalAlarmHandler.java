package com.example.alarm.handler;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.AlarmType;
import com.example.alarm.model.ProcessResult;
import com.example.alarm.repository.AlarmRecordRepository;
import org.springframework.stereotype.Component;

/**
 * 一般告警策略：写入 MySQL 告警表 + WebSocket 推送监控大屏弹窗提醒
 */
@Component
public class NormalAlarmHandler implements AlarmHandler {

    private final AlarmRecordRepository alarmRecordRepository;

    public NormalAlarmHandler(AlarmRecordRepository alarmRecordRepository) {
        this.alarmRecordRepository = alarmRecordRepository;
    }

    @Override
    public AlarmType supportType() {
        return AlarmType.NORMAL;
    }

    @Override
    public ProcessResult handle(AlarmEvent event) {
        String action = String.format(
                "设备[%s]触发一般告警[%s=%s] -> ①写入MySQL表t_alarm_record ②WebSocket推送监控大屏弹窗",
                event.getDeviceId(), event.getAlarmCode(), event.getMetricValue()
        );
        alarmRecordRepository.insertOpenAlarm(event, action);
        return ProcessResult.success("NormalAlarmHandler", action);
    }
}
