package com.example.alarm.compensation;

import com.example.alarm.compensation.client.DownstreamWorkOrderClient;
import com.example.alarm.compensation.job.CompensationReplayJob;
import com.example.alarm.compensation.model.CompensationStatus;
import com.example.alarm.compensation.model.ConsumeResult;
import com.example.alarm.compensation.model.FailCompensationRecord;
import com.example.alarm.compensation.model.WorkOrderSyncEvent;
import com.example.alarm.compensation.service.AsyncWorkOrderConsumer;
import com.example.alarm.compensation.store.FailCompensationRepository;
import com.example.alarm.compensation.store.IdempotentStore;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties = "demo.runner.enabled=false")
class AsyncIdempotentCompensationTest {

    @Autowired
    private AsyncWorkOrderConsumer consumer;

    @Autowired
    private CompensationReplayJob replayJob;

    @Autowired
    private DownstreamWorkOrderClient downstreamClient;

    @Autowired
    private IdempotentStore idempotentStore;

    @Autowired
    private FailCompensationRepository compensationRepository;

    @BeforeEach
    void setUp() {
        downstreamClient.resetFaults();
        idempotentStore.clearAll();
        compensationRepository.clearAll();
        downstreamClient.initStock("BEARING-01", "空压机主轴承", 100);
        downstreamClient.initStock("SEAL-02", "机械密封圈", 100);
        downstreamClient.initStock("FILTER-03", "工业空气滤芯", 100);
        downstreamClient.initStock("VALVE-04", "电磁卸荷阀", 100);
    }

    @Test
    void shouldSkipDuplicateKafkaMessageByMysqlIdempotentTable() {
        WorkOrderSyncEvent event = new WorkOrderSyncEvent("EVT-001", "COMP-001", "BEARING-01", 2);

        // 第 1 次消费：扣减真实 MySQL 库存 100 -> 98，并写入 t_idempotent_record
        ConsumeResult first = consumer.onKafkaMessage(event);
        assertEquals(ConsumeResult.Code.SUCCESS, first.getCode());

        // 第 2 次重复投递：Redisson 锁已释放，命中真实 MySQL 幂等表跳过
        ConsumeResult second = consumer.onKafkaMessage(event);
        assertEquals(ConsumeResult.Code.IDEMPOTENT_SKIPPED, second.getCode());

        assertEquals(98, downstreamClient.getRemainingStock("BEARING-01"));
    }

    @Test
    void shouldPreventConcurrentDuplicateByRealRedissonLock() throws Exception {
        // 模拟下游接口耗时 150ms，制造 5 线程并发抢锁窗口
        downstreamClient.setSimulatedLatencyMs(150L);
        WorkOrderSyncEvent event = new WorkOrderSyncEvent("EVT-CONCURRENT-001", "COMP-001", "SEAL-02", 1);

        int threads = 5;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch startGate = new CountDownLatch(1);
        List<Future<ConsumeResult>> futures = new ArrayList<>();

        for (int i = 0; i < threads; i++) {
            futures.add(pool.submit(() -> {
                startGate.await();
                return consumer.onKafkaMessage(event);
            }));
        }

        startGate.countDown();

        int successCount = 0;
        int lockConflictCount = 0;
        for (Future<ConsumeResult> f : futures) {
            ConsumeResult r = f.get(10, TimeUnit.SECONDS);
            if (r.getCode() == ConsumeResult.Code.SUCCESS) {
                successCount++;
            } else if (r.getCode() == ConsumeResult.Code.LOCK_CONFLICT) {
                lockConflictCount++;
            }
        }
        pool.shutdown();

        // 5 线程同时消费同一 bizId：Redisson 分布式锁保证只能 1 个成功，MySQL 库存严格 100 -> 99
        assertEquals(1, successCount);
        assertTrue(lockConflictCount >= 1);
        assertEquals(99, downstreamClient.getRemainingStock("SEAL-02"));
    }

    @Test
    void shouldPersistFailureToMysqlAndRecoverViaXxlJobReplay() {
        String bizId = "EVT-RETRY-001";
        WorkOrderSyncEvent event = new WorkOrderSyncEvent(bizId, "COMP-001", "FILTER-03", 3);

        // 模拟前 2 次下游超时，第 3 次恢复
        downstreamClient.simulateFailures(bizId, 2);

        // 第 1 次消费失败 -> 事务回滚（幂等表未写入、库存未扣）+ 落入 MySQL 补偿表 PENDING
        ConsumeResult initial = consumer.onKafkaMessage(event);
        assertEquals(ConsumeResult.Code.FAILED_SAVED_FOR_RETRY, initial.getCode());
        FailCompensationRecord record = compensationRepository.findByBizId(bizId);
        assertNotNull(record);
        assertEquals(CompensationStatus.PENDING, record.getStatus());
        assertFalse(idempotentStore.isProcessed(bizId));
        assertEquals(100, downstreamClient.getRemainingStock("FILTER-03"));

        // XXL-JOB 第 1 次重放：仍超时 -> MySQL 更新 retry_count = 1
        replayJob.replayDueTasks(0L);
        record = compensationRepository.findByBizId(bizId);
        assertEquals(CompensationStatus.PENDING, record.getStatus());
        assertEquals(1, record.getRetryCount());
        assertEquals(100, downstreamClient.getRemainingStock("FILTER-03"));

        // XXL-JOB 第 2 次重放：下游恢复 -> 成功扣减 MySQL 库存 100 -> 97，补偿表变 SUCCESS
        replayJob.replayDueTasks(0L);
        record = compensationRepository.findByBizId(bizId);
        assertEquals(CompensationStatus.SUCCESS, record.getStatus());
        assertTrue(idempotentStore.isProcessed(bizId));
        assertEquals(97, downstreamClient.getRemainingStock("FILTER-03"));
    }

    @Test
    void shouldMarkDeadInMysqlWhenExceedingMaxRetries() {
        String bizId = "EVT-DEAD-001";
        WorkOrderSyncEvent event = new WorkOrderSyncEvent(bizId, "COMP-001", "VALVE-04", 1);

        downstreamClient.simulateFailures(bizId, 10);
        consumer.onKafkaMessage(event);

        replayJob.replayDueTasks(0L);
        replayJob.replayDueTasks(0L);
        replayJob.replayDueTasks(0L);

        FailCompensationRecord record = compensationRepository.findByBizId(bizId);
        assertEquals(CompensationStatus.DEAD, record.getStatus());
        assertEquals(3, record.getRetryCount());
        assertEquals(100, downstreamClient.getRemainingStock("VALVE-04"));
    }
}
