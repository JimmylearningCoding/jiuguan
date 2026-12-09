package com.somtop.modules.item.domain;

import java.util.List;

public class ItemView {
    public Long id;
    public String itemType;
    public String name;
    public String unit;
    public String description;
    public String iconUrl;
    public Integer sellStatus;
    public Integer isCore;
    public List<SkuEntity> skus;
    public List<ComponentEntity> components;
}
