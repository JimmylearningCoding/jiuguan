package com.somtop.modules.identity.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("id_agreement")
public class AgreementEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Integer version;
    public String title;
    public String content;
    public Integer status;
    public LocalDateTime publishedAt;
}
