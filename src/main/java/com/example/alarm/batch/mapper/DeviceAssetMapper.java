package com.example.alarm.batch.mapper;

import com.example.alarm.batch.model.DeviceAssetRecord;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * MyBatis 持久层 Mapper（操作真实 MySQL 表 t_device_asset）
 *
 * 面试常问：MyBatis 批量插入百万级数据的两种主流方式对比
 * 1. XML <foreach> 拼接多值 INSERT（本类 batchInsert 采用此方式）：
 *    - 1 批 1000~2000 条合并为 1 条 SQL，单次网络往返，配合 TransactionTemplate 写法极简、性能极高；
 *    - 注意单批不能太大（如 5 万条），否则易触发 MySQL max_allowed_packet 限制或 OGNL 解析耗时。
 * 2. SqlSessionFactory.openSession(ExecutorType.BATCH) + rewriteBatchedStatements=true：
 *    - 循环调 insertOne 后统一 flushStatements()，适合单行字段特别多、担心拼接 SQL 过长的场景。
 */
public interface DeviceAssetMapper {

    /**
     * XML <foreach> 多值批量插入（见 resources/mapper/DeviceAssetMapper.xml）
     */
    int batchInsert(@Param("batchNo") int batchNo, @Param("records") List<DeviceAssetRecord> records);

    /**
     * 单条插入（如需演示 ExecutorType.BATCH 可配合此方法）
     */
    int insertOne(@Param("batchNo") int batchNo, @Param("record") DeviceAssetRecord record);

    int countAll();

    int countByBatchNo(@Param("batchNo") int batchNo);

    void truncate();
}
