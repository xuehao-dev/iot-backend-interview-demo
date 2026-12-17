package com.example.alarm.batch.service;

import com.example.alarm.batch.model.BatchSummary;
import com.example.alarm.batch.model.DeviceAssetRecord;
import com.example.alarm.batch.repository.DeviceAssetRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 【核心类】CompletableFuture + 自定义线程池 + 真实 Spring TransactionTemplate 编程式事务处理 100w 条 MySQL 数据
 *
 * 1. TransactionTemplate 由 Spring Boot 自动装配，底层连接真实 MySQL DataSourceTransactionManager；
 * 2. 每个子线程独立开启、提交或回滚自己这一批次的小事务，避免 100w 单一大事务锁表与撑爆 Undo Log；
 * 3. 若某批次中途遇到脏数据：前面已写入 MySQL 的半批数据会被真实 ROLLBACK 撤销，其余正常批次不受影响。
 */
@Service
public class ParallelBatchImportService {

    private final ThreadPoolExecutor batchExecutor;
    private final TransactionTemplate transactionTemplate;
    private final DeviceAssetRepository repository;

    public ParallelBatchImportService(@Qualifier("batchImportExecutor") ThreadPoolExecutor batchExecutor,
                                      TransactionTemplate transactionTemplate,
                                      DeviceAssetRepository repository) {
        this.batchExecutor = batchExecutor;
        this.transactionTemplate = transactionTemplate;
        this.repository = repository;
    }

    public BatchSummary importInParallel(int totalRows, int batchSize, Set<Integer> dirtyRowIndexes) {
        long startNs = System.nanoTime();
        Set<Integer> dirtySet = (dirtyRowIndexes == null) ? Collections.emptySet() : dirtyRowIndexes;

        int totalBatches = (totalRows + batchSize - 1) / batchSize;
        AtomicInteger successBatches = new AtomicInteger(0);
        AtomicInteger failedBatches = new AtomicInteger(0);
        AtomicInteger committedRows = new AtomicInteger(0);
        AtomicInteger rolledBackRows = new AtomicInteger(0);
        Map<Integer, String> failedDetails = new ConcurrentHashMap<>();

        List<CompletableFuture<Void>> futures = new ArrayList<>(totalBatches);

        for (int batchNo = 1; batchNo <= totalBatches; batchNo++) {
            final int currentBatchNo = batchNo;
            final int startRow = (batchNo - 1) * batchSize + 1;
            final int endRow = Math.min(batchNo * batchSize, totalRows);
            final int currentBatchCount = endRow - startRow + 1;

            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                try {
                    // 关键：编程式事务将 MySQL 事务边界精确控制在单个批次内
                    Integer inserted = transactionTemplate.execute(status -> {
                        List<DeviceAssetRecord> chunk = loadChunk(startRow, endRow);

                        // 查找本批是否存在模拟脏行
                        int dirtyPos = findFirstDirtyIndex(chunk, dirtySet);
                        if (dirtyPos >= 0) {
                            // 先把脏行之前的半批数据真实执行 INSERT 发给 MySQL，再抛异常触发真实 InnoDB ROLLBACK
                            if (dirtyPos > 0) {
                                repository.batchInsert(currentBatchNo, chunk.subList(0, dirtyPos));
                            }
                            int dirtyRowNo = chunk.get(dirtyPos).getRowIndex();
                            throw new IllegalArgumentException(
                                    "第 " + dirtyRowNo + " 行设备编码非法/唯一键冲突，触发第 " + currentBatchNo + " 批 MySQL 事务回滚");
                        }

                        // 整批正常 -> 单次 JDBC batchUpdate（rewriteBatchedStatements 合并为多值 INSERT）
                        repository.batchInsert(currentBatchNo, chunk);
                        return chunk.size();
                    });

                    successBatches.incrementAndGet();
                    committedRows.addAndGet(inserted != null ? inserted : 0);
                } catch (Exception ex) {
                    failedBatches.incrementAndGet();
                    rolledBackRows.addAndGet(currentBatchCount);
                    failedDetails.put(currentBatchNo, ex.getMessage());
                }
            }, batchExecutor);

            futures.add(future);
        }

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();

        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;
        return new BatchSummary(
                totalRows,
                batchSize,
                totalBatches,
                successBatches.get(),
                failedBatches.get(),
                committedRows.get(),
                rolledBackRows.get(),
                elapsedMs,
                new TreeMap<>(failedDetails)
        );
    }

    private int findFirstDirtyIndex(List<DeviceAssetRecord> chunk, Set<Integer> dirtySet) {
        if (dirtySet.isEmpty()) {
            return -1;
        }
        for (int i = 0; i < chunk.size(); i++) {
            if (dirtySet.contains(chunk.get(i).getRowIndex())) {
                return i;
            }
        }
        return -1;
    }

    private List<DeviceAssetRecord> loadChunk(int startRow, int endRow) {
        List<DeviceAssetRecord> list = new ArrayList<>(endRow - startRow + 1);
        for (int i = startRow; i <= endRow; i++) {
            list.add(new DeviceAssetRecord(i, "DEV-" + i, "WS-" + (i % 10)));
        }
        return list;
    }
}
