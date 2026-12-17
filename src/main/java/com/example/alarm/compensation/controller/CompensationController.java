package com.example.alarm.compensation.controller;

import com.example.alarm.compensation.job.CompensationReplayJob;
import com.example.alarm.compensation.model.ConsumeResult;
import com.example.alarm.compensation.model.FailCompensationRecord;
import com.example.alarm.compensation.model.WorkOrderSyncEvent;
import com.example.alarm.compensation.service.AsyncWorkOrderConsumer;
import com.example.alarm.compensation.store.FailCompensationRepository;
import org.springframework.web.bind.annotation.*;

import java.util.Collection;
import java.util.List;

/**
 * 方便用 Postman / curl 手动体验「异步幂等 + 失败补偿重放」的调试接口
 */
@RestController
@RequestMapping("/api/compensation")
public class CompensationController {

    private final AsyncWorkOrderConsumer consumer;
    private final CompensationReplayJob replayJob;
    private final FailCompensationRepository repository;

    public CompensationController(AsyncWorkOrderConsumer consumer,
                                  CompensationReplayJob replayJob,
                                  FailCompensationRepository repository) {
        this.consumer = consumer;
        this.replayJob = replayJob;
        this.repository = repository;
    }

    /** 模拟收到一条 Kafka 异步消息 */
    @PostMapping("/consume")
    public ConsumeResult simulateKafkaConsume(@RequestBody WorkOrderSyncEvent event) {
        return consumer.onKafkaMessage(event);
    }

    /** 手动触发一次 XXL-JOB 扫描重放 */
    @PostMapping("/replay")
    public List<String> triggerReplay() {
        return replayJob.replayDueTasks(0L);
    }

    /** 查看当前失败补偿表里的全部记录 */
    @GetMapping("/records")
    public Collection<FailCompensationRecord> listRecords() {
        return repository.findAll();
    }
}
