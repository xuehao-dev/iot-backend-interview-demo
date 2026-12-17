package com.example.alarm.batch.controller;

import com.example.alarm.batch.mapper.DeviceAssetMapper;
import com.example.alarm.batch.model.BatchSummary;
import com.example.alarm.batch.service.ParallelBatchImportService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Collections;
import java.util.Set;

/**
 * 方便用 curl / Postman 实时触发 MyBatis + MySQL 100 万条数据并行批处理导入
 */
@RestController
@RequestMapping("/api/batch")
public class BatchImportController {

    private final ParallelBatchImportService batchImportService;
    private final DeviceAssetMapper deviceAssetMapper;

    public BatchImportController(ParallelBatchImportService batchImportService,
                                 DeviceAssetMapper deviceAssetMapper) {
        this.batchImportService = batchImportService;
        this.deviceAssetMapper = deviceAssetMapper;
    }

    /**
     * 示例：POST http://localhost:8080/api/batch/import?total=1000000&batchSize=2000&dirtyRow=500500
     */
    @PostMapping("/import")
    public BatchSummary runBatchImport(
            @RequestParam(defaultValue = "1000000") int total,
            @RequestParam(defaultValue = "2000") int batchSize,
            @RequestParam(required = false) Integer dirtyRow) {
        deviceAssetMapper.truncate();
        Set<Integer> dirty = (dirtyRow == null) ? Collections.emptySet() : Collections.singleton(dirtyRow);
        return batchImportService.importInParallel(total, batchSize, dirty);
    }
}
