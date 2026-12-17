package com.example.alarm.model;

/**
 * 告警校验与路由的统一执行结果
 */
public class ProcessResult {

    /** 是否通过全部校验并成功执行策略 */
    private boolean handled;

    /** 终止或执行的节点名称（便于日志追踪与排查） */
    private String stage;

    /** 处理说明 */
    private String message;

    public ProcessResult() {
    }

    public ProcessResult(boolean handled, String stage, String message) {
        this.handled = handled;
        this.stage = stage;
        this.message = message;
    }

    public static ProcessResult rejected(String validatorName, String reason) {
        return new ProcessResult(false, validatorName, reason);
    }

    public static ProcessResult success(String handlerName, String message) {
        return new ProcessResult(true, handlerName, message);
    }

    public boolean isHandled() {
        return handled;
    }

    public void setHandled(boolean handled) {
        this.handled = handled;
    }

    public String getStage() {
        return stage;
    }

    public void setStage(String stage) {
        this.stage = stage;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    @Override
    public String toString() {
        return (handled ? "[已处置] " : "[已拦截] ") + stage + " -> " + message;
    }
}
