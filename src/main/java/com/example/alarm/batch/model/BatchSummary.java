package com.example.alarm.batch.model;

import java.util.Map;

/**
 * 100w 数据并行批处理的汇总报告
 */
public class BatchSummary {

    private final int totalCount;
    private final int batchSize;
    private final int totalBatches;
    private final int successBatches;
    private final int failedBatches;
    private final int committedRows;
    private final int rolledBackRows;
    private final long elapsedMs;
    /** 记录失败批次号及异常原因（便于前端导出失败明细或二次补偿） */
    private final Map<Integer, String> failedBatchDetails;

    public BatchSummary(int totalCount, int batchSize, int totalBatches,
                        int successBatches, int failedBatches,
                        int committedRows, int rolledBackRows,
                        long elapsedMs, Map<Integer, String> failedBatchDetails) {
        this.totalCount = totalCount;
        this.batchSize = batchSize;
        this.totalBatches = totalBatches;
        this.successBatches = successBatches;
        this.failedBatches = failedBatches;
        this.committedRows = committedRows;
        this.rolledBackRows = rolledBackRows;
        this.elapsedMs = elapsedMs;
        this.failedBatchDetails = failedBatchDetails;
    }

    public int getTotalCount() {
        return totalCount;
    }

    public int getBatchSize() {
        return batchSize;
    }

    public int getTotalBatches() {
        return totalBatches;
    }

    public int getSuccessBatches() {
        return successBatches;
    }

    public int getFailedBatches() {
        return failedBatches;
    }

    public int getCommittedRows() {
        return committedRows;
    }

    public int getRolledBackRows() {
        return rolledBackRows;
    }

    public long getElapsedMs() {
        return elapsedMs;
    }

    public Map<Integer, String> getFailedBatchDetails() {
        return failedBatchDetails;
    }

    @Override
    public String toString() {
        return String.format(
                "BatchSummary{总条数=%d, 每批=%d, 总批数=%d, 成功批数=%d, 失败批数=%d, 实际落库=%d条, 局部回滚=%d条, 耗时=%dms, 失败明细=%s}",
                totalCount, batchSize, totalBatches, successBatches, failedBatches,
                committedRows, rolledBackRows, elapsedMs, failedBatchDetails
        );
    }
}
