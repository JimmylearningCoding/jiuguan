package com.somtop.modules.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("id_agreement_sign")
public class AgreementSignEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long userId;
    public Long agreementId;
    public LocalDateTime signedAt;
    public String ip;
    public String ua;
}
