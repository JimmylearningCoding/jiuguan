package com.somtop.common.sms;

public interface SmsSender {
    void send(String phone, String code);
}
