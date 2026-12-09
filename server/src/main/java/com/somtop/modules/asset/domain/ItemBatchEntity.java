package com.somtop.modules.asset.domain;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;

import java.time.LocalDateTime;

@TableName("as_item_batch")
public class ItemBatchEntity {
    @TableId(type = IdType.AUTO) public Long id;
    public Long tenantId;
    public Long storeId;
    public Long playerId;
    public Long itemId;
    public Long quantity;
    public Long remaining;
    public String batchNo;
    public LocalDateTime expireAt;
    public LocalDateTime createdAt;
}
