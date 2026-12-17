package com.example.alarm.batch.service;

import com.example.alarm.batch.mapper.DeviceAssetMapper;
import com.example.alarm.batch.mapper.MigrationShardMapper;
import com.example.alarm.batch.model.DeviceAssetRecord;
import com.example.alarm.batch.model.MigrationShard;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Semaphore;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 【进阶实战：1 亿条数据迁移/批处理引擎】
 *
 * 对比 100w 数据方案，1 亿条数据必须补齐的 4 个核心架构设计（本类全部落地）：
 * 1. 两级分片（多机分布式并行 + XXL-JOB 分片广播）：
 *    - 一级逻辑分片：将 1 亿条按主键区间拆成 100 个大 Shard（每片 100w 条）持久化到 t_migration_shard；
 *    - 多台机器通过 MOD(shard_id - 1, workerTotal) = workerIndex 各领各的 Shard 并行跑，吞吐线性扩展；
 * 2. 游标推进 + Checkpoint 断点续传（绝不因宕机从 0 重跑）：
 *    - 每个小批（2000条）在一个 TransactionTemplate 事务内原子完成：
 *        ① MyBatis 批量写入目标表（生产配合分库分表/分区表 + INSERT IGNORE 幂等）
 *        ② 同步推进 t_migration_shard.cursor_id
 *    - 就算跑到第 8000 万条机器断电，重启后直接从 cursor_id + 1 继续扫源库（WHERE id > cursorId LIMIT 2000），
 *      彻底规避深分页 LIMIT 80000000, 2000！
 * 3. Semaphore 滑动窗口背压（常量 O(1) 堆内存）：
 *    - 1 亿条拆成 5 万个批次时，绝不把 5 万个 Future 堆进 List 等 allOf！
 *    - 用 Semaphore(maxInFlight) 控制内存中最多同时在途 N 个分片/批次，无论 1 亿还是 100 亿条内存都恒定几十 MB；
 * 4. 写库限速与主从延迟保护（生产扩展点）：
 *    - 可在每批提交后按限速间隔或检测 SHOW SLAVE STATUS 的 Seconds_Behind_Master 动态降速，防止打爆主库 IO。
 */
@Service
public class HundredMillionMigrationService {

    private final MigrationShardMapper shardMapper;
    private final DeviceAssetMapper deviceAssetMapper;
    private final TransactionTemplate transactionTemplate;
    private final ThreadPoolExecutor batchExecutor;

    public HundredMillionMigrationService(MigrationShardMapper shardMapper,
                                          DeviceAssetMapper deviceAssetMapper,
                                          TransactionTemplate transactionTemplate,
                                          @Qualifier("batchImportExecutor") ThreadPoolExecutor batchExecutor) {
        this.shardMapper = shardMapper;
        this.deviceAssetMapper = deviceAssetMapper;
        this.transactionTemplate = transactionTemplate;
        this.batchExecutor = batchExecutor;
    }

    /**
     * 第一步：规划亿级数据的逻辑分片并落库（例如 100,000,000 条按每片 1,000,000 拆成 100 个 Shard）
     */
    public int initShards(long totalRows, long shardSize) {
        shardMapper.truncate();
        List<MigrationShard> shards = new ArrayList<>();
        int shardId = 1;
        for (long start = 1L; start <= totalRows; start += shardSize) {
            long end = Math.min(start + shardSize - 1, totalRows);
            shards.add(new MigrationShard(shardId++, start, end));
        }
        shardMapper.batchInsertShards(shards);
        return shards.size();
    }

    /**
     * 第二步：多机分片执行入口（对应 XXL-JOB 分片广播：workerIndex = XxlJobHelper.getShardIndex(), workerTotal = getShardTotal()）
     *
     * 使用 Semaphore 限制单机同时并发执行的 Shard 数，保证常量内存 O(1) 且不把数据库连接池打满。
     */
    public int runWorkerShards(int workerIndex, int workerTotal, int batchSize, int maxConcurrentShards) {
        List<MigrationShard> myShards = shardMapper.findPendingShardsForWorker(workerIndex, workerTotal);
        Semaphore semaphore = new Semaphore(maxConcurrentShards);
        AtomicInteger completedShards = new AtomicInteger(0);
        List<CompletableFuture<Void>> futures = new ArrayList<>(myShards.size());

        for (MigrationShard shard : myShards) {
            try {
                // 背压核心：最多只允许 maxConcurrentShards 个分片同时运行，内存与连接数严格有界
                semaphore.acquire();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }

            CompletableFuture<Void> future = CompletableFuture.runAsync(() -> {
                try {
                    migrateSingleShard(shard.getShardId(), batchSize, null);
                    completedShards.incrementAndGet();
                } finally {
                    semaphore.release();
                }
            }, batchExecutor);
            futures.add(future);
        }

        CompletableFuture.allOf(futures.toArray(new CompletableFuture[0])).join();
        return completedShards.get();
    }

    /**
     * 第三步：单分片流式游标迁移 + 原子 Checkpoint 断点续传
     *
     * @param shardId       逻辑分片号
     * @param batchSize     每小批事务大小（推荐 1000 ~ 2000）
     * @param crashAfterId  测试专用：模拟游标推进超过该 ID 时机器突然宕机抛异常，用于验证断点续传（生产传 null）
     */
    public MigrationShard migrateSingleShard(int shardId, int batchSize, Long crashAfterId) {
        MigrationShard shard = shardMapper.findByShardId(shardId);
        if (shard == null) {
            throw new IllegalArgumentException("分片不存在: " + shardId);
        }
        if ("DONE".equals(shard.getStatus())) {
            return shard;
        }

        shardMapper.updateStatus(shardId, "RUNNING");

        // 从上次成功提交的 cursorId 之后接着扫（生产 SQL：WHERE id > cursorId AND id <= endId ORDER BY id LIMIT batchSize）
        long cursor = shard.getCursorId();
        long endId = shard.getEndId();

        while (cursor < endId) {
            final long batchStart = cursor + 1;
            final long batchEnd = Math.min(cursor + batchSize, endId);

            // 模拟跑到一半突然宕机/断电
            if (crashAfterId != null && batchStart > crashAfterId) {
                shardMapper.updateStatus(shardId, "FAILED");
                throw new RuntimeException("模拟机器在 cursor=" + cursor + " 处突然宕机中断！");
            }

            final boolean isLastBatch = (batchEnd == endId);
            final String nextStatus = isLastBatch ? "DONE" : "RUNNING";

            // 关键：在同一个 MySQL 事务内原子完成「批量写入目标表 + 推进 Checkpoint 游标」
            // 只要提交成功，数据与断点严格同步；若中途崩溃，两者一起回滚，重启后从旧游标精准续传！
            transactionTemplate.executeWithoutResult(status -> {
                List<DeviceAssetRecord> chunk = loadByCursor(batchStart, batchEnd);
                deviceAssetMapper.batchInsert(shardId, chunk);
                shardMapper.advanceCursor(shardId, batchEnd, chunk.size(), nextStatus);
            });

            cursor = batchEnd;
        }

        return shardMapper.findByShardId(shardId);
    }

    private List<DeviceAssetRecord> loadByCursor(long startId, long endId) {
        int size = (int) (endId - startId + 1);
        List<DeviceAssetRecord> list = new ArrayList<>(size);
        for (long id = startId; id <= endId; id++) {
            list.add(new DeviceAssetRecord((int) id, "DEV-" + id, "WS-" + (id % 10)));
        }
        return list;
    }
}
