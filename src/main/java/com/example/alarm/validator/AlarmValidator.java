package com.example.alarm.validator;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.ProcessResult;

/**
 * 【责任链模式】告警前置校验器统一接口
 *
 * 扩展方式：新增校验规则时，只需新建一个类实现本接口并加上 @Component 和 @Order(n)，
 * 无需修改任何已有代码（符合开闭原则）。
 */
public interface AlarmValidator {

    /**
     * 校验告警事件是否放行
     *
     * @param event 告警事件
     * @return 返回 null 表示校验通过、继续进入下一关；返回 rejected 的 ProcessResult 表示拦截中断
     */
    ProcessResult validate(AlarmEvent event);
}
