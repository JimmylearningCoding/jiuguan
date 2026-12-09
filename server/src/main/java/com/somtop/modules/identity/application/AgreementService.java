package com.somtop.modules.identity.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.identity.api.dto.AuthDtos.AgreementVO;
import com.somtop.modules.identity.domain.AgreementEntity;
import com.somtop.modules.identity.domain.AgreementSignEntity;
import com.somtop.modules.identity.infrastructure.AgreementMapper;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;

@Service
public class AgreementService {
    private final AgreementMapper mapper;

    public AgreementService(AgreementMapper mapper) { this.mapper = mapper; }

    public AgreementEntity latest(Long tenantId) {
        return mapper.latest(tenantId);
    }

    public boolean isSigned(Long tenantId, Long userId) {
        AgreementEntity latest = latest(tenantId);
        return latest == null || mapper.findSign(tenantId, userId, latest.id) != null;
    }

    public AgreementVO vo(Long tenantId) {
        AgreementEntity a = latest(tenantId);
        return a == null ? null : new AgreementVO(a.id, a.version, a.title, a.content);
    }

    public void accept(Long tenantId, Long userId, HttpServletRequest request) {
        AgreementEntity latest = latest(tenantId);
        if (latest == null) throw new BusinessException(ErrorCode.NOT_FOUND, "协议不存在");
        AgreementSignEntity sign = new AgreementSignEntity();
        sign.tenantId = tenantId;
        sign.userId = userId;
        sign.agreementId = latest.id;
        sign.ip = request == null ? "" : request.getRemoteAddr();
        sign.ua = request == null ? "" : request.getHeader("User-Agent");
        if (sign.ua != null && sign.ua.length() > 255) sign.ua = sign.ua.substring(0, 255);
        try {
            mapper.insertSign(sign);
        } catch (DuplicateKeyException ignored) {
            // 已签署：幂等成功
        }
    }
}
