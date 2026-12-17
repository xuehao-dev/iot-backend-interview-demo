package com.example.alarm.controller;

import com.example.alarm.model.AlarmEvent;
import com.example.alarm.model.ProcessResult;
import com.example.alarm.service.AlarmProcessService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 模拟接收告警上报的 HTTP 接口（方便用 Postman / curl 手动发请求体验）
 */
@RestController
@RequestMapping("/api/alarms")
public class AlarmController {

    private final AlarmProcessService alarmProcessService;

    public AlarmController(AlarmProcessService alarmProcessService) {
        this.alarmProcessService = alarmProcessService;
    }

    @PostMapping
    public ProcessResult receiveAlarm(@RequestBody AlarmEvent event) {
        return alarmProcessService.process(event);
    }
}
