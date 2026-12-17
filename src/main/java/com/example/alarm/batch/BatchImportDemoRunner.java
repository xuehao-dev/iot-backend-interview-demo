package com.example.alarm.batch;

import com.example.alarm.batch.model.BatchSummary;
import com.example.alarm.batch.repository.DeviceAssetRepository;
import com.example.alarm.batch.service.ParallelBatchImportService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

import java.util.Collections;

/**
 * 模块三启动演示：向真实 MySQL t_device_asset 表并行写入 100 万条数据（含脏批次局部回滚）
 */
@Component
@Order(3)
@ConditionalOnProperty(name = "demo.runner.enabled", havingValue = "true", matchIfMissing = true)
public class BatchImportDemoRunner implements CommandLineRunner {

    private final ParallelBatchImportService batchImportService;
    private final DeviceAssetRepository repository;

    public BatchImportDemoRunner(ParallelBatchImportService batchImportService,
                                 DeviceAssetRepository repository) {
        this.batchImportService = batchImportService;
        this.repository = repository;
    }

    @Override
    public void run(String... args) {
        System.out.println("================ 100w 数据并行批处理与编程式事务(真实MySQL) 演示开始 ================");

        // 真实向 MySQL t_device_asset 表导入 100 万条数据（第 500,500 行注入脏数据验证真实 InnoDB 回滚）
        repository.truncate();
        BatchSummary summary = batchImportService.importInParallel(
                1_000_000, 2_000, Collections.singleton(500_500));
        System.out.println("100w 真实 MySQL 并行导入结果: " + summary);
        System.out.println("MySQL SELECT COUNT(*) 核对 -> 总行数=" + repository.countAll()
                + "，脏批次(第251批)行数=" + repository.countByBatchNo(251));

        System.out.println("================ 演示结束（也可 POST /api/batch/import 调试）================\n");
    }
}
