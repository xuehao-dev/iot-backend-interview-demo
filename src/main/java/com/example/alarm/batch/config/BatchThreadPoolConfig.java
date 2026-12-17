package com.example.alarm.batch.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 【自定义异步线程池配置】
 *
 * 面试高频考点：
 * 1. 为什么不用 Executors.newFixedThreadPool()？
 *    -> 无界队列 LinkedBlockingQueue(Integer.MAX_VALUE) 在 100w 批量导入时容易无限堆积导致 OOM。
 * 2. 为什么不用 CompletableFuture 默认的 ForkJoinPool.commonPool()？
 *    -> commonPool 是全局共享且偏 CPU 密集型，DB 批量入库是 IO 密集型，混用会拖慢其他业务。
 * 3. 线程数为什么定在 core=8, max=12？
 *    -> 必须小于 HikariCP maximum-pool-size(20)，避免并发线程把数据库连接池打满导致等待超时或死锁！
 * 4. 拒绝策略为什么用 CallerRunsPolicy？
 *    -> 队列满时由提交线程自己执行该批次，天然形成“背压(Backpressure)”，既不丢批也不 OOM。
 */
@Configuration
public class BatchThreadPoolConfig {

    @Bean(name = "batchImportExecutor", destroyMethod = "shutdown")
    public ThreadPoolExecutor batchImportExecutor() {
        int coreSize = 8;
        int maxSize = 12;
        int queueCapacity = 64;

        AtomicInteger threadNo = new AtomicInteger(1);
        ThreadFactory namedFactory = r -> {
            Thread t = new Thread(r, "batch-import-pool-" + threadNo.getAndIncrement());
            t.setDaemon(false);
            return t;
        };

        return new ThreadPoolExecutor(
                coreSize,
                maxSize,
                60L,
                TimeUnit.SECONDS,
                new ArrayBlockingQueue<>(queueCapacity),
                namedFactory,
                new ThreadPoolExecutor.CallerRunsPolicy()
        );
    }
}
