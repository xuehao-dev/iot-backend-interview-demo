package com.example.alarm.validator;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.AlarmType;
import com.example.alarm.model.ProcessResult;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;

/**
 * 责任链第 2 关：基于真实 Redis Set 拦截“计划检修/停机中”设备的误告警
 * Redis Key：alarm:maintenance:devices
 */
@Component
@Order(2)
public class MaintenanceValidator implements AlarmValidator {

    private static final String MAINTENANCE_SET_KEY = "alarm:maintenance:devices";

    private final StringRedisTemplate stringRedisTemplate;

    public MaintenanceValidator(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @PostConstruct
    public void initDefaultMaintenanceDevice() {
        // 默认在 Redis 中将 COMP-002 标记为计划检修中，方便演示拦截效果
        stringRedisTemplate.opsForSet().add(MAINTENANCE_SET_KEY, "COMP-002");
    }

    public void markMaintenance(String deviceId) {
        stringRedisTemplate.opsForSet().add(MAINTENANCE_SET_KEY, deviceId);
    }

    public void finishMaintenance(String deviceId) {
        stringRedisTemplate.opsForSet().remove(MAINTENANCE_SET_KEY, deviceId);
    }

    @Override
    public ProcessResult validate(AlarmEvent event) {
        if (event.getAlarmType() == AlarmType.RECOVERY) {
            return null;
        }
        Boolean inMaintenance = stringRedisTemplate.opsForSet().isMember(MAINTENANCE_SET_KEY, event.getDeviceId());
        if (Boolean.TRUE.equals(inMaintenance)) {
            return ProcessResult.rejected(
                    "MaintenanceValidator",
                    "设备[" + event.getDeviceId() + "]在Redis检修名单中，拦截误告警"
            );
        }
        return null;
    }
}
