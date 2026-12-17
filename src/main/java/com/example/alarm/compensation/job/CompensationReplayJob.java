package com.example.alarm.compensation.job;

import com.example.alarm.compensation.model.CompensationStatus;
import com.example.alarm.compensation.model.ConsumeResult;
import com.example.alarm.compensation.model.FailCompensationRecord;
import com.example.alarm.compensation.model.WorkOrderSyncEvent;
import com.example.alarm.compensation.service.AsyncWorkOrderConsumer;
import com.example.alarm.compensation.store.FailCompensationRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 【定时补偿重放任务】模拟 XXL-JOB 调度执行器（扫描真实 MySQL 表 t_fail_compensation）
 * 生产环境在方法上加 @XxlJob("workOrderCompensationReplayJob") 即可接入 XXL-JOB 调度中心。
 */
@Component
public class CompensationReplayJob {

    private final FailCompensationRepository compensationRepository;
    private final AsyncWorkOrderConsumer consumer;
    private final ObjectMapper objectMapper;

    public CompensationReplayJob(FailCompensationRepository compensationRepository,
                                 AsyncWorkOrderConsumer consumer,
                                 ObjectMapper objectMapper) {
        this.compensationRepository = compensationRepository;
        this.consumer = consumer;
        this.objectMapper = objectMapper;
    }

    public List<String> replayDueTasks(long backoffBaseMs) {
        long now = System.currentTimeMillis();
        List<FailCompensationRecord> dueRecords = compensationRepository.findDuePendingRecords(now);
        List<String> logs = new ArrayList<>();

        for (FailCompensationRecord record : dueRecords) {
            try {
                WorkOrderSyncEvent event = objectMapper.readValue(record.getPayloadJson(), WorkOrderSyncEvent.class);
                ConsumeResult result = consumer.replayFromCompensation(event);

                if (result.getCode() == ConsumeResult.Code.SUCCESS
                        || result.getCode() == ConsumeResult.Code.IDEMPOTENT_SKIPPED) {
                    record.setStatus(CompensationStatus.SUCCESS);
                    record.setFailReason("");
                    compensationRepository.updateRecord(record);
                    logs.add("重放成功(已更新MySQL为SUCCESS) -> " + record.getBizId());
                } else {
                    logs.add("重放遇Redisson锁冲突，保留PENDING等待下次调度 -> " + record.getBizId());
                }
            } catch (Exception ex) {
                int nextCount = record.getRetryCount() + 1;
                record.setRetryCount(nextCount);
                record.setFailReason(ex.getMessage());

                if (nextCount >= record.getMaxRetry()) {
                    record.setStatus(CompensationStatus.DEAD);
                    compensationRepository.updateRecord(record);
                    logs.add("重放超限(" + nextCount + "/" + record.getMaxRetry()
                            + ")，MySQL标记为DEAD转人工介入 -> " + record.getBizId());
                } else {
                    long delay = backoffBaseMs * (1L << (nextCount - 1));
                    record.setNextRetryTime(System.currentTimeMillis() + delay);
                    compensationRepository.updateRecord(record);
                    logs.add("第 " + nextCount + " 次重放失败，MySQL更新退避时间 -> " + record.getBizId());
                }
            }
        }
        return logs;
    }
}
