package com.example.alarm.compensation.lock;

import java.util.concurrent.TimeUnit;

/**
 * 分布式锁抽象接口
 *
 * 生产环境实现（Redisson）：
 *   RLock lock = redissonClient.getLock(lockKey);
 *   // waitTime=0 表示抢不到立刻返回 false；不传 leaseTime 时默认启用 WatchDog 看门狗自动续期（30s）
 *   boolean acquired = lock.tryLock(0, TimeUnit.SECONDS);
 */
public interface DistributedLock {

    boolean tryLock(String lockKey, long waitTime, TimeUnit unit);

    void unlock(String lockKey);
}
