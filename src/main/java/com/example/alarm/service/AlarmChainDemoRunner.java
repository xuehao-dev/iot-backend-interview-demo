package com.example.alarm.service;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.AlarmType;
import com.example.alarm.validator.DuplicateValidator;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * 模块一启动演示：告警校验（责任链 + Redis）与策略路由（策略模式 + MySQL）
 */
@Component
@Order(1)
@ConditionalOnProperty(name = "demo.runner.enabled", havingValue = "true", matchIfMissing = true)
public class AlarmChainDemoRunner implements CommandLineRunner {

    private final AlarmProcessService service;
    private final DuplicateValidator duplicateValidator;

    public AlarmChainDemoRunner(AlarmProcessService service, DuplicateValidator duplicateValidator) {
        this.service = service;
        this.duplicateValidator = duplicateValidator;
    }

    @Override
    public void run(String... args) {
        duplicateValidator.clearAll();
        long now = System.currentTimeMillis();
        System.out.println("\n================ 告警校验与策略路由(真实Redis+MySQL) 演示开始 ================");

        System.out.println("场景1(参数缺失): " + service.process(
                new AlarmEvent("", "OVER_TEMP", AlarmType.CRITICAL, 95.0, now)));
        System.out.println("场景2(Redis检修名单拦截): " + service.process(
                new AlarmEvent("COMP-002", "OVER_TEMP", AlarmType.CRITICAL, 96.0, now)));
        System.out.println("场景3(首次严重告警入MySQL): " + service.process(
                new AlarmEvent("COMP-001", "OVER_TEMP", AlarmType.CRITICAL, 95.5, now)));
        System.out.println("场景4(Redis防重收敛拦截): " + service.process(
                new AlarmEvent("COMP-001", "OVER_TEMP", AlarmType.CRITICAL, 96.2, now + 10_000)));
        System.out.println("场景5(一般告警入MySQL): " + service.process(
                new AlarmEvent("COMP-003", "VIBRATION_WARN", AlarmType.NORMAL, 6.8, now)));
        System.out.println("场景6(告警恢复改MySQL+清Redis): " + service.process(
                new AlarmEvent("COMP-001", "OVER_TEMP", AlarmType.RECOVERY, 45.0, now + 30_000)));
        System.out.println("场景7(恢复后再次告警): " + service.process(
                new AlarmEvent("COMP-001", "OVER_TEMP", AlarmType.CRITICAL, 94.0, now + 60_000)));

        System.out.println("================ 演示结束（也可 POST /api/alarms 调试）================\n");
    }
}
