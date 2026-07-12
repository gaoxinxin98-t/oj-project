package com.bite.common.message.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.util.HashMap;
import java.util.Map;

@Component
@Slf4j
public class AliSmsService {

    @Value("${sms.aliyun.templateCode:}")
    private String templateCode;

    @Value("${sms.aliyun.sing-name:}")
    private String singName;

    @Value("${sms.is-send:false}")
    private boolean smsEnabled;

    public boolean sendMobileCode(String phone, String code) {
        Map<String, String> params = new HashMap<>();
        params.put("code", code);
        return sendTempMessage(phone, singName, templateCode, params);
    }

    public boolean sendTempMessage(String phone, String singName, String templateCode,
                                   Map<String, String> params) {
        if (!smsEnabled) {
            log.info("SMS is disabled in local mode, skip sending to phone={}, templateCode={}", phone, templateCode);
            return true;
        }
        log.error("SMS sending is enabled but Aliyun SMS SDK is not included in this local build. phone={}, signName={}, templateCode={}, params={}",
                phone, singName, templateCode, params);
        return false;
    }
}
