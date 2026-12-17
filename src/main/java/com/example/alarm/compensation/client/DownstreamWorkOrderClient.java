package com.example.alarm.compensation.client;

import com.example.alarm.compensation.model.WorkOrderSyncEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 真实 MySQL 备件库存扣减服务（操作表 t_spare_part_stock）
 * 同时保留故障注入开关（simulateFailures / setSimulatedLatencyMs），方便在真实数据库环境下复现超时与并发竞态。
 */
@Component
public class DownstreamWorkOrderClient {

    private final JdbcTemplate jdbcTemplate;

    private final ConcurrentHashMap<String, AtomicInteger> simulatedFailures = new ConcurrentHashMap<>();
    private volatile long simulatedLatencyMs = 0L;

    public DownstreamWorkOrderClient(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public void initStock(String partCode, String partName, int stock) {
        jdbcTemplate.update(
                "INSERT INTO t_spare_part_stock (part_code, part_name, stock) VALUES (?, ?, ?) " +
                        "ON DUPLICATE KEY UPDATE part_name = VALUES(part_name), stock = VALUES(stock)",
                partCode, partName, stock
        );
    }

    public void simulateFailures(String bizId, int failTimes) {
        simulatedFailures.put(bizId, new AtomicInteger(failTimes));
    }

    public void setSimulatedLatencyMs(long latencyMs) {
        this.simulatedLatencyMs = latencyMs;
    }

    public void createOrderAndDeductStock(WorkOrderSyncEvent event) {
        if (simulatedLatencyMs > 0) {
            try {
                Thread.sleep(simulatedLatencyMs);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new RuntimeException("线程被中断", e);
            }
        }

        // 模拟下游超时异常（例如 ERP 服务抖动）
        AtomicInteger remainingFails = simulatedFailures.get(event.getBizId());
        if (remainingFails != null && remainingFails.getAndDecrement() > 0) {
            throw new RuntimeException("调用下游 ERP 库存接口超时(Read timed out)");
        }

        // 真实 SQL 扣减 MySQL 库存（带 stock >= ? 防超卖条件）
        int updated = jdbcTemplate.update(
                "UPDATE t_spare_part_stock SET stock = stock - ? WHERE part_code = ? AND stock >= ?",
                event.getDeductQty(),
                event.getSparePartCode(),
                event.getDeductQty()
        );
        if (updated == 0) {
            throw new IllegalStateException("备件[" + event.getSparePartCode() + "]不存在或库存不足");
        }
    }

    public int getRemainingStock(String partCode) {
        Integer stock = jdbcTemplate.queryForObject(
                "SELECT stock FROM t_spare_part_stock WHERE part_code = ?",
                Integer.class,
                partCode
        );
        return stock == null ? 0 : stock;
    }

    public void resetFaults() {
        simulatedFailures.clear();
        simulatedLatencyMs = 0L;
    }
}
