package com.example.alarm.batch.model;

/**
 * 模拟待批量导入/迁移的设备台账数据行（100 万级）
 */
public class DeviceAssetRecord {

    private final int rowIndex;
    private final String deviceCode;
    private final String workshopCode;

    public DeviceAssetRecord(int rowIndex, String deviceCode, String workshopCode) {
        this.rowIndex = rowIndex;
        this.deviceCode = deviceCode;
        this.workshopCode = workshopCode;
    }

    public int getRowIndex() {
        return rowIndex;
    }

    public String getDeviceCode() {
        return deviceCode;
    }

    public String getWorkshopCode() {
        return workshopCode;
    }
}
