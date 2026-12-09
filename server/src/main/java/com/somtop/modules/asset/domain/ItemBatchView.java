package com.somtop.modules.asset.domain;

import java.time.LocalDateTime;

public class ItemBatchView {
    public Long id;
    public Long itemId;
    public String itemName;
    public String itemType;
    public String unit;
    public Long quantity;
    public Long remaining;
    public String batchNo;
    public LocalDateTime expireAt;
}
