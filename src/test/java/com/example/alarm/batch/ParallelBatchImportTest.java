package com.example.alarm.batch;

import com.example.alarm.batch.mapper.DeviceAssetMapper;
import com.example.alarm.batch.model.BatchSummary;
import com.example.alarm.batch.service.ParallelBatchImportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "demo.runner.enabled=false")
class ParallelBatchImportTest {

    @Autowired
    private ParallelBatchImportService batchImportService;

    @Autowired
    private DeviceAssetMapper deviceAssetMapper;

    @Autowired
    @Qualifier("batchImportExecutor")
    private ThreadPoolExecutor batchExecutor;

    @BeforeEach
    void setUp() {
        deviceAssetMapper.truncate();
    }

    @Test
    void shouldCommitAllOneMillionRowsViaMyBatisIntoRealMysql() {
        // 通过 MyBatis XML <foreach> + 编程式事务，真实向 MySQL 写入 1,000,000 条（500 批 × 2000 条）
        BatchSummary summary = batchImportService.importInParallel(1_000_000, 2_000, Collections.emptySet());
        System.out.println(">>> 100w MyBatis+MySQL 全量导入完成: " + summary);

        assertEquals(1_000_000, summary.getTotalCount());
        assertEquals(500, summary.getTotalBatches());
        assertEquals(500, summary.getSuccessBatches());
        assertEquals(0, summary.getFailedBatches());
        assertEquals(1_000_000, summary.getCommittedRows());
        assertEquals(0, summary.getRolledBackRows());
        assertEquals(1_000_000, deviceAssetMapper.countAll());
    }

    @Test
    void shouldRollbackOnlyDirtyBatchesViaMyBatisAndTransactionTemplate() {
        // 20,000 条拆成 10 批（每批 2000 条），第 1 批(行500)和第 6 批(行10500)先经 MyBatis 写入前半批再抛异常
        Set<Integer> dirtyRows = new HashSet<>(Arrays.asList(500, 10_500));

        BatchSummary summary = batchImportService.importInParallel(20_000, 2_000, dirtyRows);
        System.out.println(">>> MyBatis+MySQL 编程式事务局部回滚结果: " + summary);

        assertEquals(8, summary.getSuccessBatches());
        assertEquals(2, summary.getFailedBatches());
        assertEquals(16_000, summary.getCommittedRows());
        assertEquals(4_000, summary.getRolledBackRows());

        // 核对真实 MySQL：总行数严格 16,000，脏批次(第1批、第6批)已执行的前半批全部回滚为 0！
        assertEquals(16_000, deviceAssetMapper.countAll());
        assertEquals(0, deviceAssetMapper.countByBatchNo(1));
        assertEquals(0, deviceAssetMapper.countByBatchNo(6));
        assertEquals(2_000, deviceAssetMapper.countByBatchNo(2));
        assertTrue(summary.getFailedBatchDetails().containsKey(1));
        assertTrue(summary.getFailedBatchDetails().containsKey(6));
    }

    @Test
    void shouldUseBoundedQueueAndCallerRunsPolicy() {
        assertTrue(batchExecutor.getQueue() instanceof ArrayBlockingQueue);
        assertTrue(batchExecutor.getRejectedExecutionHandler() instanceof ThreadPoolExecutor.CallerRunsPolicy);
    }
}
