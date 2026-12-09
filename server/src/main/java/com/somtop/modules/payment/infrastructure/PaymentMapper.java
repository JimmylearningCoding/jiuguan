package com.somtop.modules.payment.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.payment.domain.PaymentEntity;
import com.somtop.modules.payment.domain.PaymentView;
import org.apache.ibatis.annotations.*;

import java.time.LocalDate;
import java.util.List;

@Mapper
public interface PaymentMapper extends BaseMapper<PaymentEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM pm_payment WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND biz_type='ORDER' AND biz_id=#{orderId} AND deleted_at IS NULL ORDER BY id")
    List<PaymentEntity> listByOrder(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("orderId") Long orderId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COALESCE(SUM(amount_cent),0) FROM pm_payment WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND biz_type='ORDER' AND biz_id=#{orderId} AND status IN (1,3) AND deleted_at IS NULL")
    long paid(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("orderId") Long orderId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM pm_payment WHERE idempotency_key=#{key} AND deleted_at IS NULL LIMIT 1")
    PaymentEntity findByIdem(@Param("key") String key);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT pay.id,pay.biz_type AS bizType,pay.biz_id AS bizId,p.sid,p.name AS playerName,pay.method,pay.amount_cent AS amountCent,pay.status,pay.remark,pay.paid_at AS paidAt " +
            "FROM pm_payment pay JOIN as_player p ON p.id=pay.player_id " +
            "WHERE pay.tenant_id=#{tenantId} AND pay.store_id=#{storeId} AND pay.deleted_at IS NULL " +
            "AND (#{method} IS NULL OR pay.method=#{method}) AND (#{date} IS NULL OR DATE(pay.paid_at)=#{date}) " +
            "ORDER BY pay.id DESC LIMIT #{offset},#{limit}")
    List<PaymentView> ledger(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                             @Param("method") String method, @Param("date") LocalDate date,
                             @Param("offset") int offset, @Param("limit") int limit);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT method AS method, COALESCE(SUM(amount_cent),0) AS amountCent, COUNT(1) AS count FROM pm_payment " +
            "WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND status IN (1,3) AND deleted_at IS NULL " +
            "AND (#{date} IS NULL OR DATE(paid_at)=#{date}) GROUP BY method ORDER BY method")
    java.util.List<java.util.Map<String,Object>> summary(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                                                         @Param("date") LocalDate date);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COALESCE(SUM(amount_cent),0) FROM pm_payment WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND status IN (1,3) AND deleted_at IS NULL " +
            "AND (#{date} IS NULL OR DATE(paid_at)=#{date})")
    long total(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("date") LocalDate date);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COALESCE(SUM(amount_cent),0) FROM pm_refund WHERE tenant_id=#{tenantId} AND store_id=#{storeId} AND status IN (1,3) AND deleted_at IS NULL " +
            "AND (#{date} IS NULL OR DATE(refunded_at)=#{date})")
    long refundTotal(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId, @Param("date") LocalDate date);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT COUNT(1) FROM pm_payment pay WHERE pay.tenant_id=#{tenantId} AND pay.store_id=#{storeId} AND pay.deleted_at IS NULL " +
            "AND (#{method} IS NULL OR pay.method=#{method}) AND (#{date} IS NULL OR DATE(pay.paid_at)=#{date})")
    long ledgerCount(@Param("tenantId") Long tenantId, @Param("storeId") Long storeId,
                     @Param("method") String method, @Param("date") LocalDate date);
}
