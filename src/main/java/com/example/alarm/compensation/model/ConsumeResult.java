package com.example.alarm.compensation.model;

/**
 * 异步消费执行结果
 */
public class ConsumeResult {

    public enum Code {
        /** 首次执行成功 */
        SUCCESS,
        /** 命中幂等记录，直接跳过不重复执行 */
        IDEMPOTENT_SKIPPED,
        /** 抢分布式锁失败（其他线程/节点正在处理同一 bizId），防并发冲突 */
        LOCK_CONFLICT,
        /** 下游异常，已持久化至失败补偿表等待 XXL-JOB 定时重放 */
        FAILED_SAVED_FOR_RETRY
    }

    private final Code code;
    private final String message;

    public ConsumeResult(Code code, String message) {
        this.code = code;
        this.message = message;
    }

    public static ConsumeResult of(Code code, String message) {
        return new ConsumeResult(code, message);
    }

    public Code getCode() {
        return code;
    }

    public String getMessage() {
        return message;
    }

    @Override
    public String toString() {
        return "[" + code + "] " + message;
    }
}
