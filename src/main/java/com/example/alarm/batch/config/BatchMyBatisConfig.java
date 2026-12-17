package com.example.alarm.batch.config;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.context.annotation.Configuration;

/**
 * 扫描 batch 模块下的 MyBatis Mapper 接口
 * （放在模块内部配置类上，避免影响未引入 batch 包的其他分支）
 */
@Configuration
@MapperScan("com.example.alarm.batch.mapper")
public class BatchMyBatisConfig {
}
