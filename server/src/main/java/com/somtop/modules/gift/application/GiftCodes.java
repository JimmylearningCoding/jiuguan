package com.somtop.modules.gift.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.security.SecureRandom;

public final class GiftCodes {
    private static final SecureRandom RANDOM = new SecureRandom();

    private GiftCodes() {}

    public static String normalize(String input) {
        if (input == null || input.isBlank()) throw new BusinessException(ErrorCode.BAD_REQUEST, "请输入礼包码");
        String code = input.trim().toUpperCase();
        return code.matches("[0-9]{6}") ? "GIFT-" + code : code;
    }

    public static String next(JdbcTemplate jdbc) {
        for (int attempt = 0; attempt < 50; attempt++) {
            String code = "GIFT-" + String.format("%06d", RANDOM.nextInt(1_000_000));
            Integer used = jdbc.queryForObject("SELECT COUNT(1) FROM mk_gift_voucher WHERE code=?", Integer.class, code);
            if (used != null && used == 0) return code;
        }
        throw new BusinessException(ErrorCode.BUSINESS_ERROR, "礼包码暂不可用，请稍后重试");
    }
}
