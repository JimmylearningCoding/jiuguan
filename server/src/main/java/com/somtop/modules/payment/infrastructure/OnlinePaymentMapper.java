package com.somtop.modules.payment.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.payment.domain.OnlinePaymentEntity;
import org.apache.ibatis.annotations.*;

import java.time.LocalDateTime;

@Mapper
public interface OnlinePaymentMapper extends BaseMapper<OnlinePaymentEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM pm_online_payment WHERE out_trade_no=#{outTradeNo} AND deleted_at IS NULL LIMIT 1")
    OnlinePaymentEntity findByOutTradeNo(@Param("outTradeNo") String outTradeNo);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM pm_online_payment WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND biz_type=#{bizType} AND biz_id=#{bizId} AND deleted_at IS NULL LIMIT 1")
    OnlinePaymentEntity findByBiz(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                  @Param("bizType") String bizType, @Param("bizId") String bizId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM pm_online_payment WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND customer_id=#{customerId} AND id=#{id} AND deleted_at IS NULL LIMIT 1")
    OnlinePaymentEntity findForCustomer(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                        @Param("customerId") Long customerId, @Param("id") Long id);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM pm_online_payment WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND id=#{id} AND deleted_at IS NULL LIMIT 1")
    OnlinePaymentEntity findForStore(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("id") Long id);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE pm_online_payment SET provider_trade_no=#{providerTradeNo},channel=#{channel},pay_url=#{payUrl},expires_at=#{expiresAt},updated_at=NOW(3),version=version+1 WHERE id=#{id} AND status='CREATED' AND deleted_at IS NULL")
    int updateInit(@Param("id") Long id, @Param("providerTradeNo") String providerTradeNo,
                   @Param("channel") String channel, @Param("payUrl") String payUrl,
                   @Param("expiresAt") LocalDateTime expiresAt);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE pm_online_payment SET status='PAID',provider_trade_no=COALESCE(#{providerTradeNo},provider_trade_no),channel=COALESCE(#{channel},channel),paid_at=#{paidAt},updated_at=NOW(3),version=version+1 WHERE id=#{id} AND status='CREATED' AND deleted_at IS NULL")
    int markPaid(@Param("id") Long id, @Param("providerTradeNo") String providerTradeNo,
                 @Param("channel") String channel, @Param("paidAt") LocalDateTime paidAt);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE pm_online_payment SET fulfill_status='FULFILLED',fulfilled_at=#{fulfilledAt},fulfill_error=NULL,updated_at=NOW(3),version=version+1 WHERE id=#{id} AND status='PAID' AND deleted_at IS NULL")
    int markFulfilled(@Param("id") Long id, @Param("fulfilledAt") LocalDateTime fulfilledAt);

    @InterceptorIgnore(tenantLine = "true")
    @Update("UPDATE pm_online_payment SET fulfill_status='FAILED',fulfill_error=LEFT(#{error},255),updated_at=NOW(3),version=version+1 WHERE id=#{id} AND status='PAID' AND deleted_at IS NULL")
    int markFulfillFailed(@Param("id") Long id, @Param("error") String error);
}
