package com.example.alarm.compensation;

import com.example.alarm.compensation.client.DownstreamWorkOrderClient;
import com.example.alarm.compensation.job.CompensationReplayJob;
import com.example.alarm.compensation.model.WorkOrderSyncEvent;
import com.example.alarm.compensation.service.AsyncWorkOrderConsumer;
import com.example.alarm.compensation.store.FailCompensationRepository;
import com.example.alarm.compensation.store.IdempotentStore;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 模块二启动演示：真实 Redisson 分布式锁 + MySQL 幂等表/库存表/失败补偿表
 */
@Component
@Order(2)
@ConditionalOnProperty(name = "demo.runner.enabled", havingValue = "true", matchIfMissing = true)
public class CompensationDemoRunner implements CommandLineRunner {

    private final AsyncWorkOrderConsumer consumer;
    private final CompensationReplayJob replayJob;
    private final DownstreamWorkOrderClient downstreamClient;
    private final IdempotentStore idempotentStore;
    private final FailCompensationRepository compensationRepository;

    public CompensationDemoRunner(AsyncWorkOrderConsumer consumer,
                                  CompensationReplayJob replayJob,
                                  DownstreamWorkOrderClient downstreamClient,
                                  IdempotentStore idempotentStore,
                                  FailCompensationRepository compensationRepository) {
        this.consumer = consumer;
        this.replayJob = replayJob;
        this.downstreamClient = downstreamClient;
        this.idempotentStore = idempotentStore;
        this.compensationRepository = compensationRepository;
    }

    @Override
    public void run(String... args) {
        idempotentStore.clearAll();
        compensationRepository.clearAll();
        downstreamClient.resetFaults();
        downstreamClient.initStock("BEARING-01", "空压机主轴承", 100);
        downstreamClient.initStock("FILTER-02", "工业空气滤芯", 100);

        System.out.println("================ 异步幂等与失败补偿(真实Redisson+MySQL) 演示开始 ================");

        WorkOrderSyncEvent evt1 = new WorkOrderSyncEvent("DEMO-EVT-001", "COMP-001", "BEARING-01", 1);
        System.out.println("场景A1(首次消费扣MySQL库存): " + consumer.onKafkaMessage(evt1));
        System.out.println("场景A2(Kafka重复推送命中幂等表): " + consumer.onKafkaMessage(evt1));

        WorkOrderSyncEvent evt2 = new WorkOrderSyncEvent("DEMO-EVT-002", "COMP-001", "FILTER-02", 2);
        downstreamClient.simulateFailures("DEMO-EVT-002", 1);
        System.out.println("场景B1(下游超时写MySQL补偿表): " + consumer.onKafkaMessage(evt2));
        List<String> replayLogs = replayJob.replayDueTasks(0L);
        System.out.println("场景B2(XXL-JOB扫描MySQL重放): " + replayLogs);
        System.out.println("MySQL 核对剩余库存 -> BEARING-01=" + downstreamClient.getRemainingStock("BEARING-01")
                + "(原100扣1), FILTER-02=" + downstreamClient.getRemainingStock("FILTER-02") + "(原100扣2)");

        System.out.println("================ 演示结束（也可 POST /api/compensation/consume 调试）================\n");
    }
}
