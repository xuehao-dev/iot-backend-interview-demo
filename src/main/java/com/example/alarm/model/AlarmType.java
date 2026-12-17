package com.example.alarm.model;

/**
 * 告警处理类型枚举：策略路由的核心分发 Key
 */
public enum AlarmType {
    /** 严重告警：需要入库 + 自动派发维修工单 + 短信通知 */
    CRITICAL,
    /** 一般告警：需要入库 + WebSocket 推大屏弹窗 */
    NORMAL,
    /** 告警恢复：清除告警 + 关闭工单 + 解除防重抑制 */
    RECOVERY
}
