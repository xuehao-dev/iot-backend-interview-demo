package com.example.alarm.handler;

import com.example.alarm.model.AlarmType;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * 【策略模式】策略路由器
 * 利用 Spring 构造器注入自动收集所有 AlarmHandler 实现类，并构建 O(1) 查找的路由 Map。
 */
@Component
public class AlarmHandlerRouter {

    private final Map<AlarmType, AlarmHandler> handlerMap;

    public AlarmHandlerRouter(List<AlarmHandler> handlers) {
        Map<AlarmType, AlarmHandler> map = new EnumMap<>(AlarmType.class);
        for (AlarmHandler handler : handlers) {
            AlarmType type = handler.supportType();
            if (map.containsKey(type)) {
                throw new IllegalStateException("重复注册了告警处理器类型: " + type);
            }
            map.put(type, handler);
        }
        this.handlerMap = Collections.unmodifiableMap(map);
    }

    public AlarmHandler route(AlarmType type) {
        AlarmHandler handler = handlerMap.get(type);
        if (handler == null) {
            throw new IllegalArgumentException("未找到对应的告警策略处理器: " + type);
        }
        return handler;
    }
}
