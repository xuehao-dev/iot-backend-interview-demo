package com.example.alarm.compensation.model;

/**
 * 失败补偿记录状态
 */
public enum CompensationStatus {
    /** 待定时任务扫描重试 */
    PENDING,
    /** 补偿重放成功 */
    SUCCESS,
    /** 超过最大重试次数，转人工排查告警 */
    DEAD
}
