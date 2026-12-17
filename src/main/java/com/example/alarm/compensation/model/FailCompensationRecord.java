package com.example.alarm.compensation.model;

/**
 * 失败补偿表实体（生产对应 MySQL 表：t_fail_compensation）
 *
 * 建表核心字段建议：
 * - biz_id (UNIQUE KEY，防止同一失败业务插入多条重复补偿任务)
 * - payload (TEXT/JSON，保存原始请求报文用于原样重放)
 * - fail_reason (VARCHAR，保存最后一次异常原因，便于排查)
 * - status (PENDING / SUCCESS / DEAD)
 * - retry_count / max_retry
 * - next_retry_time (加联合索引 idx_status_next_retry(status, next_retry_time)，供 XXL-JOB 高效扫描)
 */
public class FailCompensationRecord {

    private String bizId;
    private String payloadJson;
    private String failReason;
    private CompensationStatus status;
    private int retryCount;
    private int maxRetry;
    private long nextRetryTime;

    public FailCompensationRecord(String bizId, String payloadJson, String failReason,
                                  int maxRetry, long nextRetryTime) {
        this.bizId = bizId;
        this.payloadJson = payloadJson;
        this.failReason = failReason;
        this.status = CompensationStatus.PENDING;
        this.retryCount = 0;
        this.maxRetry = maxRetry;
        this.nextRetryTime = nextRetryTime;
    }

    public String getBizId() {
        return bizId;
    }

    public String getPayloadJson() {
        return payloadJson;
    }

    public void setPayloadJson(String payloadJson) {
        this.payloadJson = payloadJson;
    }

    public String getFailReason() {
        return failReason;
    }

    public void setFailReason(String failReason) {
        this.failReason = failReason;
    }

    public CompensationStatus getStatus() {
        return status;
    }

    public void setStatus(CompensationStatus status) {
        this.status = status;
    }

    public int getRetryCount() {
        return retryCount;
    }

    public void setRetryCount(int retryCount) {
        this.retryCount = retryCount;
    }

    public int getMaxRetry() {
        return maxRetry;
    }

    public long getNextRetryTime() {
        return nextRetryTime;
    }

    public void setNextRetryTime(long nextRetryTime) {
        this.nextRetryTime = nextRetryTime;
    }

    @Override
    public String toString() {
        return "FailCompensationRecord{bizId='" + bizId + "', status=" + status
                + ", retry=" + retryCount + "/" + maxRetry
                + ", failReason='" + failReason + "'}";
    }
}
