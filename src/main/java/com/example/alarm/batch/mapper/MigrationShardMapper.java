package com.example.alarm.batch.mapper;

import com.example.alarm.batch.model.MigrationShard;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 亿级数据迁移分片 Checkpoint MyBatis Mapper
 */
public interface MigrationShardMapper {

    int batchInsertShards(@Param("shards") List<MigrationShard> shards);

    MigrationShard findByShardId(@Param("shardId") int shardId);

    /**
     * 按多机分片规则领取当前机器负责的未完成分片（模拟 XXL-JOB 分片广播：MOD(shard_id, workerTotal) = workerIndex）
     */
    List<MigrationShard> findPendingShardsForWorker(@Param("workerIndex") int workerIndex,
                                                    @Param("workerTotal") int workerTotal);

    /**
     * 推进游标 Checkpoint（与数据批量写入处于同一个 MySQL 事务，保证数据与断点严格一致！）
     */
    int advanceCursor(@Param("shardId") int shardId,
                      @Param("newCursorId") long newCursorId,
                      @Param("addedRows") int addedRows,
                      @Param("status") String status);

    int updateStatus(@Param("shardId") int shardId, @Param("status") String status);

    int countAll();

    void truncate();
}
