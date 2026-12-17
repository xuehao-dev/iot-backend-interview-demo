package com.example.alarm.validator;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.ProcessResult;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

/**
 * 责任链第 1 关：基础参数完整性校验
 */
@Component
@Order(1)
public class ParamValidator implements AlarmValidator {

    @Override
    public ProcessResult validate(AlarmEvent event) {
        if (event == null) {
            return ProcessResult.rejected("ParamValidator", "告警事件为空");
        }
        if (!StringUtils.hasText(event.getDeviceId()) || !StringUtils.hasText(event.getAlarmCode())) {
            return ProcessResult.rejected("ParamValidator", "缺少设备ID或告警编码");
        }
        if (event.getAlarmType() == null) {
            return ProcessResult.rejected("ParamValidator", "缺少告警类型");
        }
        if (event.getTimestamp() == null || event.getTimestamp() <= 0) {
            return ProcessResult.rejected("ParamValidator", "采集时间戳非法");
        }
        return null; // 放行，进入下一关
    }
}
