package com.somtop.modules.payment.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.payment.domain.OnlineCallbackEntity;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

@Mapper
public interface OnlineCallbackMapper extends BaseMapper<OnlineCallbackEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM pm_online_callback WHERE provider=#{provider} AND dedupe_key=#{dedupeKey} AND deleted_at IS NULL LIMIT 1")
    OnlineCallbackEntity findByDedupe(@Param("provider") String provider, @Param("dedupeKey") String dedupeKey);
}
