package com.somtop.modules.identity.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.audit.application.AuditService;
import com.somtop.modules.identity.api.dto.AuthDtos.UserVO;
import com.somtop.modules.identity.domain.MembershipEntity;
import com.somtop.modules.identity.domain.RoleEntity;
import com.somtop.modules.identity.domain.UserEntity;
import com.somtop.modules.identity.domain.UserView;
import com.somtop.modules.identity.infrastructure.MembershipMapper;
import com.somtop.modules.identity.infrastructure.RoleMapper;
import com.somtop.modules.identity.infrastructure.UserMapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;

@Service
public class UserService {
    private final UserMapper userMapper;
    private final MembershipMapper membershipMapper;
    private final RoleMapper roleMapper;
    private final PasswordEncoder passwordEncoder;
    private final AuditService auditService;

    public UserService(UserMapper userMapper, MembershipMapper membershipMapper, RoleMapper roleMapper,
                       PasswordEncoder passwordEncoder, AuditService auditService) {
        this.userMapper = userMapper;
        this.membershipMapper = membershipMapper;
        this.roleMapper = roleMapper;
        this.passwordEncoder = passwordEncoder;
        this.auditService = auditService;
    }

    public List<UserVO> list() {
        return membershipMapper.listUsers(TenantContext.tenantId(), TenantContext.storeId()).stream()
                .map(this::toVO).toList();
    }

    @Transactional
    public UserVO create(String username, String password, String nickname, String phone, Long roleId) {
        validatePassword(password);
        Long tenantId = TenantContext.tenantId();
        Long storeId = TenantContext.storeId();
        if (userMapper.findForLogin(tenantId, username) != null) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "登录名已存在");
        }
        RoleEntity role = requireRole(tenantId, storeId, roleId);
        UserEntity user = new UserEntity();
        user.tenantId = tenantId;
        user.username = username;
        user.passwordHash = passwordEncoder.encode(password);
        user.nickname = nickname;
        user.phone = phone;
        user.status = 1;
        userMapper.insert(user);

        MembershipEntity membership = new MembershipEntity();
        membership.tenantId = tenantId;
        membership.storeId = storeId;
        membership.userId = user.id;
        membership.roleId = role.id;
        membership.displayName = nickname == null || nickname.isBlank() ? username : nickname;
        membership.status = 1;
        membershipMapper.insert(membership);
        auditService.record("USER_CREATE", "USER", user.id, 1, Map.of("username", username, "role", role.roleKey));
        return new UserVO(user.id, user.username, user.nickname, user.phone, user.status,
                role.id, role.roleKey, membership.displayName, null, user.lastLoginIp,
                user.lastLoginAt == null ? null : user.lastLoginAt.toString(), role.roleName, membership.id);
    }

    @Transactional
    public void update(Long userId, String nickname, String phone, Long roleId) {
        UserEntity user = requireUser(userId);
        if (isPlatformSuper(userId)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "平台超级管理员不能由门店修改");
        if (nickname != null) user.nickname = nickname;
        if (phone != null) user.phone = phone;
        userMapper.updateById(user);
        if (roleId != null) {
            RoleEntity role = requireRole(user.tenantId, TenantContext.storeId(), roleId);
            membershipMapper.updateRole(user.tenantId, TenantContext.storeId(), userId, role.id);
        }
        auditService.record("USER_UPDATE", "USER", userId, 1, Map.of("roleId", roleId == null ? 0 : roleId));
    }

    public void updateStatus(Long userId, int status) {
        if (status != 0 && status != 1) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法状态");
        if (isPlatformSuper(userId)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "平台超级管理员不能由门店停用");
        UserEntity user = requireUser(userId);
        user.status = status;
        userMapper.updateById(user);
        auditService.record("USER_STATUS", "USER", userId, 2, Map.of("status", status));
    }

    public void resetPassword(Long userId, String password) {
        validatePassword(password);
        UserEntity user = requireUser(userId);
        userMapper.resetPassword(user.id, user.tenantId, passwordEncoder.encode(password));
        auditService.record("USER_RESET_PASSWORD", "USER", userId, 2, Map.of());
    }

    private UserEntity requireUser(Long userId) {
        UserEntity user = userMapper.findByIdIgnoreTenant(userId);
        if (user == null || !user.tenantId.equals(TenantContext.tenantId())) {
            throw new BusinessException(ErrorCode.NOT_FOUND, "员工不存在");
        }
        if (membershipMapper.countMembership(TenantContext.tenantId(), TenantContext.storeId(), userId) == 0) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "员工不在当前门店");
        }
        return user;
    }

    private boolean isPlatformSuper(Long userId) {
        return membershipMapper.listByUser(TenantContext.tenantId(), userId).stream().anyMatch(m -> "SUPER_ADMIN".equals(m.roleKey));
    }

    private void validatePassword(String password) {
        if (password == null || !password.matches("^(?=.*[A-Z])(?=.*[a-z])(?=.*[0-9])\\S{8,32}$")) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "密码须为 8-32 位，同时包含大写字母、小写字母和数字，不能包含空格");
        }
    }

    private RoleEntity requireRole(Long tenantId, Long storeId, Long roleId) {
        RoleEntity role = roleMapper.findByIdIgnoreTenant(roleId);
        if (role == null || !role.tenantId.equals(tenantId) || !role.storeId.equals(storeId) || role.status != 1) {
            throw new BusinessException(ErrorCode.BUSINESS_ERROR, "角色不属于当前门店");
        }
        return role;
    }

    private UserVO toVO(UserView v) {
        return new UserVO(v.id, v.username, v.nickname, v.phone, v.status, v.roleId, v.roleKey,
                v.displayName, v.createdAt == null ? null : v.createdAt.toString(), v.loginIp,
                v.loginDate == null ? null : v.loginDate.toString(), v.roleName, v.membershipId);
    }

    @Transactional
    public void removeFromStore(Long userId) {
        if (TenantContext.userId().equals(userId)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "不能移出当前登录账号");
        if (isPlatformSuper(userId)) throw new BusinessException(ErrorCode.BUSINESS_ERROR, "平台超级管理员不能移出门店");
        UserEntity user = requireUser(userId);
        int n = membershipMapper.removeMembership(TenantContext.tenantId(), TenantContext.storeId(), userId);
        if (n == 0) throw new BusinessException(ErrorCode.NOT_FOUND, "员工不在当前门店");
        auditService.record("USER_REMOVE_STORE", "USER", userId, 2, Map.of("username", user.username));
    }
}
