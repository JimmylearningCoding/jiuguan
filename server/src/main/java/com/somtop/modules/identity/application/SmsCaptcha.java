package com.somtop.modules.identity.application;

import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.Path2D;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.List;
import java.util.UUID;

@Service
public class SmsCaptcha {
    public record Challenge(String id, String image) {}
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final DefaultRedisScript<Long> BUDGET = new DefaultRedisScript<>("""
            local n = redis.call('INCR', KEYS[1])
            if n == 1 then redis.call('EXPIRE', KEYS[1], 60) end
            return n
            """, Long.class);
    private final StringRedisTemplate redis;

    public SmsCaptcha(StringRedisTemplate redis) { this.redis = redis; }

    public Challenge issue(Long storeId, String phone) {
        // Bound image rendering even if callers keep rotating phone numbers.
        limit("sms:images:phone:" + phone, 12);
        limit("sms:images:all", 600);
        String id = UUID.randomUUID().toString();
        String answer = String.format(java.util.Locale.ROOT, "%04d", RANDOM.nextInt(10000));
        String image = render(answer);
        redis.opsForValue().set("sms:image:" + id, storeId + ":" + phone + ":" + answer, Duration.ofMinutes(2));
        return new Challenge(id, image);
    }

    private void limit(String key, int max) {
        Long count = redis.execute(BUDGET, List.of(key));
        if (count == null || count > max)
            throw new BusinessException(ErrorCode.RATE_LIMITED, "获取图形验证码过于频繁，请稍后重试");
    }

    public void consume(Long storeId, String phone, String id, String answer) {
        String expected = redis.opsForValue().getAndDelete("sms:image:" + id);
        if (!(storeId + ":" + phone + ":" + answer).equals(expected))
            throw new BusinessException(ErrorCode.BAD_REQUEST, "图形验证码错误或已过期，请重新输入");
    }

    // Minimal Linux servers may have no fonts installed. Draw strokes directly.
    private static void drawDigit(Graphics2D g, char digit) {
        Path2D p = new Path2D.Double();
        switch (digit) {
            case '0' -> p.append(new java.awt.geom.Ellipse2D.Double(-14,-23,28,46), false);
            case '1' -> { p.moveTo(-10,-13); p.lineTo(2,-23); p.lineTo(2,23); p.moveTo(-9,23); p.lineTo(13,23); }
            case '2' -> { p.moveTo(-14,-12); p.curveTo(-9,-34,23,-22,10,-3); p.lineTo(-14,23); p.lineTo(15,23); }
            case '3' -> { p.moveTo(-13,-18); p.curveTo(9,-35,25,-6,-3,-2); p.curveTo(24,-3,15,35,-14,18); }
            case '4' -> { p.moveTo(9,23); p.lineTo(9,-23); p.lineTo(-16,9); p.lineTo(16,9); }
            case '5' -> { p.moveTo(13,-22); p.lineTo(-11,-22); p.lineTo(-13,-2); p.curveTo(18,-17,23,34,-13,20); }
            case '6' -> { p.moveTo(10,-22); p.quadTo(-15,-20,-14,11); p.append(new java.awt.geom.Ellipse2D.Double(-14,-4,28,27),false); }
            case '7' -> { p.moveTo(-15,-22); p.lineTo(14,-22); p.lineTo(-6,23); }
            case '8' -> { p.append(new java.awt.geom.Ellipse2D.Double(-12,-23,24,21),false); p.append(new java.awt.geom.Ellipse2D.Double(-14,-2,28,25),false); }
            case '9' -> { g.rotate(Math.PI); drawDigit(g,'6'); return; }
            default -> throw new IllegalArgumentException("Invalid digit");
        }
        g.draw(p);
    }

    static String render(String digits) {
        BufferedImage image = new BufferedImage(240, 92, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
            g.setColor(new Color(0xffefd7));
            g.fillRect(0, 0, 240, 92);
            g.setColor(new Color(0xd8b790));
            for (int i = 0; i < 150; i++) g.fillOval(RANDOM.nextInt(240), RANDOM.nextInt(92), 3, 3);
            g.setStroke(new BasicStroke(3));
            for (int i = 0; i < 4; i++) g.drawLine(0, RANDOM.nextInt(92), 240, RANDOM.nextInt(92));
            g.setStroke(new BasicStroke(7, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
            for (int i = 0; i < digits.length(); i++) {
                var transform = g.getTransform();
                g.translate(38 + i * 54 + RANDOM.nextInt(8), 44 + RANDOM.nextInt(10));
                g.rotate(RANDOM.nextDouble() * .46 - .23);
                g.setColor(new Color(64 + RANDOM.nextInt(70), 32 + RANDOM.nextInt(35), 38));
                drawDigit(g, digits.charAt(i));
                g.setTransform(transform);
            }
        } finally { g.dispose(); }
        try (var out = new ByteArrayOutputStream()) {
            ImageIO.write(image, "png", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException ex) {
            throw new IllegalStateException("无法生成图形验证码", ex);
        }
    }
}
