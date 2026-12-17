package com.example.alarm.handler;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.AlarmType;
import com.example.alarm.model.ProcessResult;

/**
 * 【策略模式】告警处理器统一接口
 *
 * 扩展方式：新增一种告警类型（或工单状态流转）时，只需新建一个类实现本接口并加上 @Component，
 * AlarmHandlerRouter 会在启动时自动将其注册进路由表，彻底消除 if-else。
 */
public interface AlarmHandler {

    /**
     * 声明当前策略负责处理的告警类型（路由 Key）
     */
    AlarmType supportType();

    /**
     * 执行具体的业务处置动作
     */
    ProcessResult handle(AlarmEvent event);
}
