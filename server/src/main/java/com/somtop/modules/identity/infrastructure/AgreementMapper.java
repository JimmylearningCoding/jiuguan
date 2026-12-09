package com.somtop.modules.identity.infrastructure;

import com.baomidou.mybatisplus.annotation.InterceptorIgnore;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.somtop.modules.identity.domain.AgreementEntity;
import com.somtop.modules.identity.domain.AgreementSignEntity;
import org.apache.ibatis.annotations.*;

@Mapper
public interface AgreementMapper extends BaseMapper<AgreementEntity> {
    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM id_agreement WHERE tenant_id=#{tenantId} AND status=1 AND deleted_at IS NULL ORDER BY version DESC LIMIT 1")
    AgreementEntity latest(@Param("tenantId") Long tenantId);

    @InterceptorIgnore(tenantLine = "true")
    @Select("SELECT * FROM id_agreement_sign WHERE tenant_id=#{tenantId} AND user_id=#{userId} AND agreement_id=#{agreementId} AND deleted_at IS NULL LIMIT 1")
    AgreementSignEntity findSign(@Param("tenantId") Long tenantId, @Param("userId") Long userId, @Param("agreementId") Long agreementId);

    @Insert("INSERT INTO id_agreement_sign(tenant_id,user_id,agreement_id,signed_at,ip,ua) VALUES(#{tenantId},#{userId},#{agreementId},NOW(3),#{ip},#{ua})")
    int insertSign(AgreementSignEntity sign);
}
