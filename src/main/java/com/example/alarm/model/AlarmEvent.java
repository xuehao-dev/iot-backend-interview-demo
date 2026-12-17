package com.example.alarm.model;

/**
 * 告警事件模型（对应从 Kafka / ThingsBoard 规则链消费到的标准告警消息）
 */
public class AlarmEvent {

    /** 设备唯一标识，如 COMP-001（1号空压机） */
    private String deviceId;

    /** 告警编码，如 OVER_TEMP（温度过高） */
    private String alarmCode;

    /** 告警类型/级别：决定后续路由到哪个策略处理器 */
    private AlarmType alarmType;

    /** 触发告警时的指标数值，如 95.5 */
    private Double metricValue;

    /** 设备侧采集时间戳（毫秒） */
    private Long timestamp;

    public AlarmEvent() {
    }

    public AlarmEvent(String deviceId, String alarmCode, AlarmType alarmType, Double metricValue, Long timestamp) {
        this.deviceId = deviceId;
        this.alarmCode = alarmCode;
        this.alarmType = alarmType;
        this.metricValue = metricValue;
        this.timestamp = timestamp;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }

    public String getAlarmCode() {
        return alarmCode;
    }

    public void setAlarmCode(String alarmCode) {
        this.alarmCode = alarmCode;
    }

    public AlarmType getAlarmType() {
        return alarmType;
    }

    public void setAlarmType(AlarmType alarmType) {
        this.alarmType = alarmType;
    }

    public Double getMetricValue() {
        return metricValue;
    }

    public void setMetricValue(Double metricValue) {
        this.metricValue = metricValue;
    }

    public Long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(Long timestamp) {
        this.timestamp = timestamp;
    }

    @Override
    public String toString() {
        return "AlarmEvent{" +
                "deviceId='" + deviceId + '\'' +
                ", alarmCode='" + alarmCode + '\'' +
                ", alarmType=" + alarmType +
                ", metricValue=" + metricValue +
                ", timestamp=" + timestamp +
                '}';
    }
}
