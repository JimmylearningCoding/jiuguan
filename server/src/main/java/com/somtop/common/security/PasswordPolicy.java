package com.somtop.common.security;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;

/** Shared local account password rule for staff and customer accounts. */
public final class PasswordPolicy {
    private PasswordPolicy() {}

    public static final String MESSAGE = "密码须为 8-32 位，同时包含大写字母、小写字母和数字，不能包含空格";

    public static boolean valid(String password) {
        return password != null && password.matches("^(?=.*[A-Z])(?=.*[a-z])(?=.*[0-9])\\S{8,32}$");
    }

    public static void requireValid(String password) {
        if (!valid(password)) throw new BusinessException(ErrorCode.BAD_REQUEST, MESSAGE);
    }
}
