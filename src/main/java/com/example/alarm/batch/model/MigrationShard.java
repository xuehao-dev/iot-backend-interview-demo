package com.example.alarm.batch.model;

/**
 * 亿级数据迁移逻辑分片实体（对应 MySQL 表 t_migration_shard）
 */
public class MigrationShard {

    private int shardId;
    private long startId;
    private long endId;
    /** 当前已提交落库的游标位置（初始为 startId - 1，每次事务提交推进） */
    private long cursorId;
    /** INIT / RUNNING / DONE / FAILED */
    private String status;
    private long committedRows;

    public MigrationShard() {
    }

    public MigrationShard(int shardId, long startId, long endId) {
        this.shardId = shardId;
        this.startId = startId;
        this.endId = endId;
        this.cursorId = startId - 1;
        this.status = "INIT";
        this.committedRows = 0L;
    }

    public int getShardId() {
        return shardId;
    }

    public void setShardId(int shardId) {
        this.shardId = shardId;
    }

    public long getStartId() {
        return startId;
    }

    public void setStartId(long startId) {
        this.startId = startId;
    }

    public long getEndId() {
        return endId;
    }

    public void setEndId(long endId) {
        this.endId = endId;
    }

    public long getCursorId() {
        return cursorId;
    }

    public void setCursorId(long cursorId) {
        this.cursorId = cursorId;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public long getCommittedRows() {
        return committedRows;
    }

    public void setCommittedRows(long committedRows) {
        this.committedRows = committedRows;
    }

    @Override
    public String toString() {
        return "MigrationShard{shardId=" + shardId
                + ", range=[" + startId + ".." + endId + "]"
                + ", cursorId=" + cursorId
                + ", status='" + status + '\''
                + ", committedRows=" + committedRows + '}';
    }
}
