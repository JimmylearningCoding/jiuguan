package com.somtop.modules.identity.domain;

import java.time.LocalDateTime;

public class UserView {
    public Long id;
    public String username;
    public String nickname;
    public String phone;
    public Integer status;
    public LocalDateTime createdAt;
    public Long roleId;
    public String roleKey;
    public String displayName;
    public String loginIp;
    public LocalDateTime loginDate;
    public String roleName;
    public Long membershipId;
}
