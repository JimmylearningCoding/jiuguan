package com.somtop.common.security;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.ByteBuffer;
import java.time.Instant;

/** RFC 6238 TOTP（SHA1/6位/30秒）；本地可用 local-code 便于联调。 */
@Service
public class TotpService {
    private final String localCode;
    private final boolean localBypass;

    public TotpService(@Value("${somtop.mfa.local-code:123456}") String localCode,
                       @Value("${somtop.mfa.local-bypass:false}") boolean localBypass) {
        this.localCode = localCode;
        this.localBypass = localBypass;
    }

    public boolean verify(String base32Secret, String code) {
        if (code == null || code.isBlank()) return false;
        if (localBypass && localCode.equals(code)) return true;
        if (base32Secret == null || base32Secret.isBlank()) return false;
        long counter = Instant.now().getEpochSecond() / 30;
        for (long c = counter - 1; c <= counter + 1; c++) {
            if (generate(base32Secret, c).equals(code)) return true;
        }
        return false;
    }

    String generate(String base32Secret, long counter) {
        try {
            byte[] key = base32Decode(base32Secret);
            byte[] data = ByteBuffer.allocate(8).putLong(counter).array();
            Mac mac = Mac.getInstance("HmacSHA1");
            mac.init(new SecretKeySpec(key, "HmacSHA1"));
            byte[] hash = mac.doFinal(data);
            int offset = hash[hash.length - 1] & 0xf;
            int binary = ((hash[offset] & 0x7f) << 24)
                    | ((hash[offset + 1] & 0xff) << 16)
                    | ((hash[offset + 2] & 0xff) << 8)
                    | (hash[offset + 3] & 0xff);
            return String.format("%06d", binary % 1_000_000);
        } catch (Exception e) {
            return "";
        }
    }

    private static byte[] base32Decode(String s) {
        String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZ234567";
        String clean = s.trim().replace("=", "").replace(" ", "").toUpperCase();
        int buffer = 0, bits = 0;
        byte[] out = new byte[clean.length() * 5 / 8];
        int index = 0;
        for (char c : clean.toCharArray()) {
            int val = alphabet.indexOf(c);
            if (val < 0) throw new IllegalArgumentException("invalid base32");
            buffer = (buffer << 5) | val;
            bits += 5;
            if (bits >= 8) {
                out[index++] = (byte) ((buffer >> (bits - 8)) & 0xff);
                bits -= 8;
            }
        }
        return out;
    }
}
