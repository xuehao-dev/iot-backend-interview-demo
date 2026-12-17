package com.example.alarm.batch;

import com.example.alarm.batch.mapper.DeviceAssetMapper;
import com.example.alarm.batch.mapper.MigrationShardMapper;
import com.example.alarm.batch.model.MigrationShard;
import com.example.alarm.batch.service.HundredMillionMigrationService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

/**
 * 亿级（100,000,000 条）数据迁移架构测试：
 * 1. 验证 1 亿条数据拆分为 100 个逻辑分片，由 4 台机器按 XXL-JOB 分片规则不重不漏领取；
 * 2. 验证真实 MySQL 游标推进 + 宕机中断 + 断点续传，重启后零重复、零丢失完整收官。
 */
@SpringBootTest(properties = "demo.runner.enabled=false")
class HundredMillionMigrationTest {

    @Autowired
    private HundredMillionMigrationService migrationService;

    @Autowired
    private MigrationShardMapper shardMapper;

    @Autowired
    private DeviceAssetMapper deviceAssetMapper;

    @BeforeEach
    void setUp() {
        shardMapper.truncate();
        deviceAssetMapper.truncate();
    }

    @Test
    void shouldPartitionOneHundredMillionRowsAcrossFourWorkersWithoutOverlap() {
        // 1 亿条数据按每片 100 万条，在真实 MySQL t_migration_shard 表规划 100 个分片
        int shardCount = migrationService.initShards(100_000_000L, 1_000_000L);
        assertEquals(100, shardCount);
        assertEquals(100, shardMapper.countAll());

        // 模拟 4 台机器（XXL-JOB 分片广播 workerTotal=4）各自领取所属分片
        Set<Integer> assignedShardIds = new HashSet<>();
        long totalCoveredRows = 0L;

        for (int workerIndex = 0; workerIndex < 4; workerIndex++) {
            List<MigrationShard> workerShards = shardMapper.findPendingShardsForWorker(workerIndex, 4);
            assertEquals(25, workerShards.size());
            for (MigrationShard s : workerShards) {
                assertTrue(assignedShardIds.add(s.getShardId()), "分片不可重复分配");
                totalCoveredRows += (s.getEndId() - s.getStartId() + 1);
            }
        }

        // 4 台机器合计不重不漏覆盖全部 100 个分片、精确 100,000,000（1 亿）条数据！
        assertEquals(100, assignedShardIds.size());
        assertEquals(100_000_000L, totalCoveredRows);
    }

    @Test
    void shouldResumeFromExactMysqlCheckpointAfterCrashWithoutDuplicateOrLoss() {
        // 构造 20,000 条（每片 10,000 条共 2 片）真实写入本地 MySQL，验证单分片断点续传
        migrationService.initShards(20_000L, 10_000L);

        // 第 1 次运行分片 1（ID 1..10000，每批 2000）：模拟跑到 cursor=4000（40%）时机器突然宕机！
        RuntimeException crashEx = assertThrows(RuntimeException.class,
                () -> migrationService.migrateSingleShard(1, 2_000, 4_000L));
        assertTrue(crashEx.getMessage().contains("cursor=4000"));

        // 核对真实 MySQL 断点表与目标表：游标稳稳停在 4000，且已安全落库 4000 行
        MigrationShard crashedShard = shardMapper.findByShardId(1);
        assertEquals("FAILED", crashedShard.getStatus());
        assertEquals(4_000L, crashedShard.getCursorId());
        assertEquals(4_000L, crashedShard.getCommittedRows());
        assertEquals(4_000, deviceAssetMapper.countByBatchNo(1));

        // 第 2 次重启续传（crashAfterId=null）：自动从 4001 接着跑到 10000，不重跑前 4000 条！
        MigrationShard resumedShard = migrationService.migrateSingleShard(1, 2_000, null);
        assertEquals("DONE", resumedShard.getStatus());
        assertEquals(10_000L, resumedShard.getCursorId());
        assertEquals(10_000L, resumedShard.getCommittedRows());
        // 核对真实 MySQL t_device_asset：严格 10,000 行（既没丢行，也没重复写前 4000 行！）
        assertEquals(10_000, deviceAssetMapper.countByBatchNo(1));

        // 跑完机器剩余分片（演示 Semaphore 限流并发）
        int finished = migrationService.runWorkerShards(0, 1, 2_000, 2);
        assertEquals(1, finished); // 分片 1 已 DONE 被自动跳过，只执行了未完成的分片 2
        assertEquals(20_000, deviceAssetMapper.countAll());
    }
}
