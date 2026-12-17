package com.example.alarm.validator;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.AlarmType;
import com.example.alarm.model.ProcessResult;
import org.springframework.core.annotation.Order;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.TimeUnit;

/**
 * 责任链第 3 关：基于真实 Redis SET NX EX 实现 5 分钟告警防重与收敛
 *
 * 对应生产 Redis 命令：
 *   SET alarm:dedup:{deviceId}:{alarmCode} 1 EX 300 NX
 */
@Component
@Order(3)
public class DuplicateValidator implements AlarmValidator {

    private static final String DEDUP_PREFIX = "alarm:dedup:";
    private static final String COUNT_PREFIX = "alarm:dedup:cnt:";
    private static final long DEDUP_WINDOW_SECONDS = 300L;

    private final StringRedisTemplate stringRedisTemplate;

    public DuplicateValidator(StringRedisTemplate stringRedisTemplate) {
        this.stringRedisTemplate = stringRedisTemplate;
    }

    @Override
    public ProcessResult validate(AlarmEvent event) {
        if (event.getAlarmType() == AlarmType.RECOVERY) {
            return null;
        }

        String dedupKey = DEDUP_PREFIX + event.getDeviceId() + ":" + event.getAlarmCode();
        String countKey = COUNT_PREFIX + event.getDeviceId() + ":" + event.getAlarmCode();

        // 原子写入防重标记：成功说明是窗口内首次触发，失败说明 5 分钟内已触发过
        Boolean firstTrigger = stringRedisTemplate.opsForValue()
                .setIfAbsent(dedupKey, "1", DEDUP_WINDOW_SECONDS, TimeUnit.SECONDS);

        if (Boolean.FALSE.equals(firstTrigger)) {
            Long repeatCount = stringRedisTemplate.opsForValue().increment(countKey);
            return ProcessResult.rejected(
                    "DuplicateValidator",
                    "设备[" + event.getDeviceId() + "]告警[" + event.getAlarmCode()
                            + "]在5分钟内重复触发(Redis累计第" + repeatCount + "次)，已收敛不重复派单"
            );
        }

        stringRedisTemplate.opsForValue().set(countKey, "1", DEDUP_WINDOW_SECONDS, TimeUnit.SECONDS);
        return null;
    }

    /**
     * 告警恢复时清理 Redis 防重 Key，保证后续再次故障可立刻触发新告警
     */
    public void clearDedup(String deviceId, String alarmCode) {
        stringRedisTemplate.delete(DEDUP_PREFIX + deviceId + ":" + alarmCode);
        stringRedisTemplate.delete(COUNT_PREFIX + deviceId + ":" + alarmCode);
    }

    public void clearAll() {
        Set<String> dedupKeys = stringRedisTemplate.keys(DEDUP_PREFIX + "*");
        if (dedupKeys != null && !dedupKeys.isEmpty()) {
            stringRedisTemplate.delete(dedupKeys);
        }
    }
}
