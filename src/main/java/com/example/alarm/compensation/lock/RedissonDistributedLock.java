package com.example.alarm.compensation.lock;

import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

/**
 * 真实 Redisson 分布式锁实现（连接本地 Redis 6379）
 *
 * 面试关键细节：
 * 1. 调用 tryLock(waitTime, unit) 不显式传 leaseTime -> 自动启用 Redisson WatchDog 看门狗，
 *    默认加锁 30s，后台每 10s 自动续期，防止业务耗时较长导致锁提前过期；
 * 2. 释放锁时必须判断 isLocked() && isHeldByCurrentThread()，避免误删其他线程持有的锁。
 */
@Component
public class RedissonDistributedLock implements DistributedLock {

    private final RedissonClient redissonClient;

    public RedissonDistributedLock(RedissonClient redissonClient) {
        this.redissonClient = redissonClient;
    }

    @Override
    public boolean tryLock(String lockKey, long waitTime, TimeUnit unit) {
        RLock lock = redissonClient.getLock(lockKey);
        try {
            return lock.tryLock(waitTime, unit);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }

    @Override
    public void unlock(String lockKey) {
        RLock lock = redissonClient.getLock(lockKey);
        if (lock.isLocked() && lock.isHeldByCurrentThread()) {
            lock.unlock();
        }
    }
}
