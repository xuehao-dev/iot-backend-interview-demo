package com.example.alarm.compensation.service;

import com.example.alarm.compensation.client.DownstreamWorkOrderClient;
import com.example.alarm.compensation.lock.DistributedLock;
import com.example.alarm.compensation.model.ConsumeResult;
import com.example.alarm.compensation.model.WorkOrderSyncEvent;
import com.example.alarm.compensation.store.FailCompensationRepository;
import com.example.alarm.compensation.store.IdempotentStore;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.concurrent.TimeUnit;

/**
 * 【核心类】真实 Redisson 分布式锁 + MySQL 幂等表唯一索引 + 本地事务原子提交 + MySQL 失败补偿表
 */
@Service
public class AsyncWorkOrderConsumer {

    private static final String LOCK_PREFIX = "lock:workorder:sync:";
    private static final int DEFAULT_MAX_RETRY = 3;

    private final DistributedLock distributedLock;
    private final IdempotentStore idempotentStore;
    private final FailCompensationRepository compensationRepository;
    private final DownstreamWorkOrderClient downstreamClient;
    private final TransactionTemplate transactionTemplate;
    private final ObjectMapper objectMapper;

    public AsyncWorkOrderConsumer(DistributedLock distributedLock,
                                  IdempotentStore idempotentStore,
                                  FailCompensationRepository compensationRepository,
                                  DownstreamWorkOrderClient downstreamClient,
                                  TransactionTemplate transactionTemplate,
                                  ObjectMapper objectMapper) {
        this.distributedLock = distributedLock;
        this.idempotentStore = idempotentStore;
        this.compensationRepository = compensationRepository;
        this.downstreamClient = downstreamClient;
        this.transactionTemplate = transactionTemplate;
        this.objectMapper = objectMapper;
    }

    public ConsumeResult onKafkaMessage(WorkOrderSyncEvent event) {
        return handleInternal(event, false, 0L);
    }

    public ConsumeResult replayFromCompensation(WorkOrderSyncEvent event) {
        return handleInternal(event, true, 0L);
    }

    public ConsumeResult handleInternal(WorkOrderSyncEvent event, boolean isReplay, long retryDelayMs) {
        String bizId = event.getBizId();
        String lockKey = LOCK_PREFIX + bizId;

        // 1. 真实 Redisson 分布式锁（不传 leaseTime -> 自动开启 WatchDog 续期）
        boolean locked = distributedLock.tryLock(lockKey, 0, TimeUnit.SECONDS);
        if (!locked) {
            return ConsumeResult.of(
                    ConsumeResult.Code.LOCK_CONFLICT,
                    "bizId[" + bizId + "]正在被其他线程/节点处理，Redisson分布式锁拦截并发冲突"
            );
        }

        try {
            // 2. 查 MySQL 幂等表（挡住锁释放后的历史重复投递）
            if (idempotentStore.isProcessed(bizId)) {
                return ConsumeResult.of(
                        ConsumeResult.Code.IDEMPOTENT_SKIPPED,
                        "bizId[" + bizId + "]已存在MySQL幂等表，跳过不重复扣库存"
                );
            }

            // 3. 在同一个 MySQL 事务中执行「写入幂等唯一键 + 扣减备件库存」
            //    一旦下游扣库存抛异常，幂等记录也会一起回滚，确保后续 XXL-JOB 重放能正常重新执行！
            transactionTemplate.executeWithoutResult(status -> {
                idempotentStore.markProcessed(bizId);
                downstreamClient.createOrderAndDeductStock(event);
            });

            return ConsumeResult.of(
                    ConsumeResult.Code.SUCCESS,
                    "bizId[" + bizId + "]建单并扣减MySQL备件[" + event.getSparePartCode()
                            + " x" + event.getDeductQty() + "]成功"
            );

        } catch (DuplicateKeyException dupEx) {
            // 极端情况下（例如锁意外失效），MySQL 唯一索引 uk_biz_id 作为最后一道绝对防重底线
            return ConsumeResult.of(
                    ConsumeResult.Code.IDEMPOTENT_SKIPPED,
                    "bizId[" + bizId + "]触发MySQL唯一索引幂等兜底，已跳过"
            );
        } catch (Exception ex) {
            // 4. 首次消费失败 -> 持久化到 MySQL 表 t_fail_compensation，正常提交 Kafka Offset 不堵死分区
            if (!isReplay) {
                String payloadJson = toJson(event);
                long nextRetryTime = System.currentTimeMillis() + retryDelayMs;
                compensationRepository.saveOrUpdatePending(
                        bizId, payloadJson, ex.getMessage(), DEFAULT_MAX_RETRY, nextRetryTime
                );
                return ConsumeResult.of(
                        ConsumeResult.Code.FAILED_SAVED_FOR_RETRY,
                        "bizId[" + bizId + "]执行失败(" + ex.getMessage() + ")，已写入MySQL失败补偿表等待重放"
                );
            }
            throw ex;
        } finally {
            // 5. finally 释放 Redisson 分布式锁
            distributedLock.unlock(lockKey);
        }
    }

    private String toJson(WorkOrderSyncEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (JsonProcessingException e) {
            throw new IllegalStateException("序列化补偿报文失败", e);
        }
    }
}
