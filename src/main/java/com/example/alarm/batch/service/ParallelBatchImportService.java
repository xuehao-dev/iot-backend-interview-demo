package com.example.alarm.batch.service;

import com.example.alarm.batch.mapper.DeviceAssetMapper;
import com.example.alarm.batch.model.BatchSummary;
import com.example.alarm.batch.model.DeviceAssetRecord;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.*;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 【核心类】CompletableFuture + 自定义线程池 + MyBatis 批量插入 + Spring 编程式事务（TransactionTemplate）处理 100w 条数据
 *
 * 1. TransactionTemplate 由 Spring Boot 自动装配，mybatis-spring 自动把每个子线程的 SqlSession
 *    绑定到该线程当前的 Spring DataSourceTransactionManager 事务上；
 * 2. 每个子线程独立开启、提交或回滚自己这一批次的小事务，避免 100w 单一大事务锁表与撑爆 Undo Log；
 * 3. 某批次中途遇到脏数据时，先通过 MyBatis 写入的前半批数据会被 MySQL InnoDB 真实 ROLLBACK 撤销，
 *    其余正常批次不受任何影响。
 */
@Service
public class ParallelBatchImportService {

    private final ThreadPoolExecutor batchExecutor;
    private final TransactionTemplate transactionTemplate;
    private final DeviceAssetMapper deviceAssetMapper;

    public ParallelBatchImportService(@Qualifier("batchImportExecutor") ThreadPoolExecutor batchExecutor,
                                      TransactionTemplate transactionTemplate,
                                      DeviceAssetMapper deviceAssetMapper) {
        this.batchExecutor = batchExecutor;
        this.transactionTemplate = transactionTemplate;
        this.deviceAssetMapper = deviceAssetMapper;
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
                    // 关键：编程式事务将 MyBatis + MySQL 的事务边界精确控制在单个批次内
                    Integer inserted = transactionTemplate.execute(status -> {
                        List<DeviceAssetRecord> chunk = loadChunk(startRow, endRow);

                        int dirtyPos = findFirstDirtyIndex(chunk, dirtySet);
                        if (dirtyPos >= 0) {
                            // 先通过 MyBatis 把脏行之前的半批数据真实写入 MySQL，再抛异常验证 InnoDB 事务回滚
                            if (dirtyPos > 0) {
                                deviceAssetMapper.batchInsert(currentBatchNo, chunk.subList(0, dirtyPos));
                            }
                            int dirtyRowNo = chunk.get(dirtyPos).getRowIndex();
                            throw new IllegalArgumentException(
                                    "第 " + dirtyRowNo + " 行设备编码非法/唯一键冲突，触发第 " + currentBatchNo + " 批 MyBatis+MySQL 事务回滚");
                        }

                        // 整批正常 -> 调用 MyBatis XML <foreach> 批量插入
                        deviceAssetMapper.batchInsert(currentBatchNo, chunk);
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
