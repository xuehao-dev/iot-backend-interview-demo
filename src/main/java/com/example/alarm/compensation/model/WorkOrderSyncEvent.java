package com.example.alarm.compensation.model;

/**
 * 模拟从 Kafka 消费到的异步业务事件：
 * 例：空压机触发严重告警后，异步去外部工单/库存系统“创建维修工单 + 扣减备件库存”
 */
public class WorkOrderSyncEvent {

    /**
     * 全局唯一业务标识（幂等 Key 的核心！例如：ALARM-EVT-20261213-001）
     * 同一笔业务无论 Kafka 推几次、重放几次，bizId 都相同。
     */
    private String bizId;

    /** 设备编号，如 COMP-001 */
    private String deviceId;

    /** 需要预扣减的备件编码，如 BEARING-01（轴承） */
    private String sparePartCode;

    /** 扣减数量 */
    private int deductQty;

    public WorkOrderSyncEvent() {
    }

    public WorkOrderSyncEvent(String bizId, String deviceId, String sparePartCode, int deductQty) {
        this.bizId = bizId;
        this.deviceId = deviceId;
        this.sparePartCode = sparePartCode;
        this.deductQty = deductQty;
    }

    public String getBizId() {
        return bizId;
    }

    public void setBizId(String bizId) {
        this.bizId = bizId;
    }

    public String getDeviceId() {
        return deviceId;
    }

    public void setDeviceId(String deviceId) {
        this.deviceId = deviceId;
    }

    public String getSparePartCode() {
        return sparePartCode;
    }

    public void setSparePartCode(String sparePartCode) {
        this.sparePartCode = sparePartCode;
    }

    public int getDeductQty() {
        return deductQty;
    }

    public void setDeductQty(int deductQty) {
        this.deductQty = deductQty;
    }

    @Override
    public String toString() {
        return "WorkOrderSyncEvent{bizId='" + bizId + "', deviceId='" + deviceId
                + "', sparePartCode='" + sparePartCode + "', deductQty=" + deductQty + "}";
    }
}
