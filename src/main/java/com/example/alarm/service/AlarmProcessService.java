package com.example.alarm.service;

import com.example.alarm.handler.AlarmHandler;
import com.example.alarm.handler.AlarmHandlerRouter;
import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.ProcessResult;
import com.example.alarm.validator.AlarmValidator;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 核心编排服务：串联「责任链前置校验」与「策略模式路由执行」
 *
 * 注意这里干干净净不到 25 行代码，没有任何 if-else 业务分支：
 * 1. Spring 自动把所有 AlarmValidator 按 @Order 顺序注入 List
 * 2. AlarmHandlerRouter 根据 alarmType O(1) 路由到具体处理器
 */
@Service
public class AlarmProcessService {

    private final List<AlarmValidator> validators;
    private final AlarmHandlerRouter handlerRouter;

    public AlarmProcessService(List<AlarmValidator> validators, AlarmHandlerRouter handlerRouter) {
        this.validators = validators;
        this.handlerRouter = handlerRouter;
    }

    public ProcessResult process(AlarmEvent event) {
        // 第一阶段：责任链逐关校验（任一关不通过立即短路拦截）
        for (AlarmValidator validator : validators) {
            ProcessResult rejectResult = validator.validate(event);
            if (rejectResult != null) {
                return rejectResult;
            }
        }

        // 第二阶段：策略模式路由到对应处理器执行
        AlarmHandler handler = handlerRouter.route(event.getAlarmType());
        return handler.handle(event);
    }
}
