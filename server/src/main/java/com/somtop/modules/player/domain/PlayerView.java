package com.somtop.modules.player.domain;

import java.time.LocalDateTime;

public class PlayerView {
    public Long id;
    public Long tenantId;
    public Long storeId;
    public String sid;
    public Long customerId;
    public String name;
    public String phone;
    public String avatarUrl;
    public Integer status;
    public Integer specialScore;
    public Long principalCent;
    public Long bonusCent;
    public Long frozenCent;
    public LocalDateTime createdAt;
}
