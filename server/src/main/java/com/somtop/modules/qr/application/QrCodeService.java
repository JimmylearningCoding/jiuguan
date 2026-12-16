package com.somtop.modules.qr.application;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.MultiFormatWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.context.TenantContext;
import com.somtop.common.exception.BusinessException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.env.Profiles;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Service
public class QrCodeService {
    private final JdbcTemplate jdbc;
    private final String h5BaseUrl;
    private final String defaultEnv;
    private final Map<String, CachedPng> pngCache = new ConcurrentHashMap<>();
    private static final int PNG_CACHE_MAX = 2000;
    private static final long PNG_CACHE_TTL_MS = 60L * 60 * 1000;

    private record CachedPng(byte[] bytes, long expiresAt) {}

    public QrCodeService(JdbcTemplate jdbc,
                         @Value("${somtop.h5.base-url:http://localhost:5276}") String h5BaseUrl,
                         @Value("${somtop.qr.env:local}") String defaultEnv) {
        this.jdbc = jdbc;
        this.h5BaseUrl = h5BaseUrl.replaceAll("/$", "");
        this.defaultEnv = defaultEnv;
    }

    public String storeUrl() {
        return h5BaseUrl + "/?storeId=" + TenantContext.storeId();
    }

    public String seatUrl(Long roomId, Integer seatNo) {
        return h5BaseUrl + "/?storeId=" + TenantContext.storeId() + "&roomId=" + roomId + "&seatNo=" + seatNo;
    }

    public String boothUrl(Long boothId) {
        booth(boothId);
        return h5BaseUrl + "/?storeId=" + TenantContext.storeId() + "&boothId=" + boothId;
    }

    public Map<String, Object> booth(Long boothId) {
        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT id,booth_no AS boothNo,name FROM bt_booth WHERE id=? AND tenant_id=? AND store_id=? AND status=1 AND deleted_at IS NULL",
                boothId, TenantContext.tenantId(), TenantContext.storeId());
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "吧台或卡座不存在或已停用");
        return rows.get(0);
    }

    public byte[] boothPng(Long boothId) { return png(boothUrl(boothId), 320); }

    @EventListener(ApplicationReadyEvent.class)
    public void refreshLocalTestSeatUrls(ApplicationReadyEvent event) {
        if (!event.getApplicationContext().getEnvironment().acceptsProfiles(Profiles.of("local"))) return;
        List<Map<String, Object>> demoRooms = jdbc.queryForList(
                "SELECT id,tenant_id,store_id,seat_count FROM bt_room WHERE store_id=11 " +
                        "AND name IN ('1号桌','2号桌','3号桌','4号桌') AND status=1 AND deleted_at IS NULL");
        for (Map<String, Object> room : demoRooms) {
            long roomId = ((Number) room.get("id")).longValue();
            long tenantId = ((Number) room.get("tenant_id")).longValue();
            long storeId = ((Number) room.get("store_id")).longValue();
            int seatCount = ((Number) room.get("seat_count")).intValue();
            for (int seat = 1; seat <= seatCount; seat++) {
                jdbc.update("INSERT INTO bt_seat_qrcode(tenant_id,store_id,room_id,seat_no,env,qr_url) " +
                                "VALUES(?,?,?,?, 'develop', ?) ON DUPLICATE KEY UPDATE " +
                                "qr_url=VALUES(qr_url),deleted_at=NULL,updated_at=NOW(3)",
                        tenantId, storeId, roomId, seat,
                        h5BaseUrl + "/?storeId=" + storeId + "&roomId=" + roomId + "&seatNo=" + seat);
            }
        }
        jdbc.update("UPDATE bt_seat_qrcode q JOIN bt_room r ON r.id=q.room_id AND r.tenant_id=q.tenant_id " +
                        "AND r.store_id=q.store_id SET q.qr_url=CONCAT(?, '/?storeId=', q.store_id, " +
                        "'&roomId=', q.room_id, '&seatNo=', q.seat_no) " +
                        "WHERE q.env='develop' AND q.deleted_at IS NULL AND r.deleted_at IS NULL",
                h5BaseUrl);
    }

    public byte[] storePng() { return png(storeUrl(), 320); }

    public byte[] seatPng(Long roomId, Integer seatNo) {
        Map<String, Object> room = room(roomId);
        int seatCount = ((Number) room.get("seatCount")).intValue();
        if (seatNo == null || seatNo < 1 || seatNo > seatCount) {
            throw new BusinessException(ErrorCode.BAD_REQUEST, "座位号超出范围");
        }
        return png(seatUrl(roomId, seatNo), 320);
    }

    public Map<String, Object> roomSeatCodes(Long roomId, String env) {
        Map<String, Object> room = room(roomId);
        String e = normalizeEnv(env);
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT seat_no AS seatNo,qr_url AS qrUrl FROM bt_seat_qrcode WHERE tenant_id=? AND store_id=? AND room_id=? AND env=? AND deleted_at IS NULL", TenantContext.tenantId(), TenantContext.storeId(), roomId, e);
        Map<Integer, String> generated = new HashMap<>();
        for (Map<String, Object> r : rows) generated.put(((Number) r.get("seatNo")).intValue(), String.valueOf(r.get("qrUrl")));
        int count = ((Number) room.get("seatCount")).intValue();
        List<Map<String, Object>> seats = new java.util.ArrayList<>();
        for (int i = 1; i <= count; i++) {
            seats.add(Map.of("seatNo", i, "generated", generated.containsKey(i), "qrUrl", generated.getOrDefault(i, "")));
        }
        return Map.of("room", room, "env", e, "seats", seats);
    }

    public List<Map<String, Object>> generateRoom(Long roomId, String env) {
        Map<String, Object> room = room(roomId);
        int count = ((Number) room.get("seatCount")).intValue();
        for (int i = 1; i <= count; i++) ensureSeatCode(roomId, i, env);
        return (List<Map<String, Object>>) roomSeatCodes(roomId, env).get("seats");
    }

    public List<Map<String, Object>> listSeatCodes(Long roomId) {
        return jdbc.queryForList("SELECT id,room_id AS roomId,seat_no AS seatNo,env,qr_url AS qrUrl,updated_at AS updatedAt FROM bt_seat_qrcode WHERE tenant_id=? AND store_id=? AND room_id=? AND deleted_at IS NULL ORDER BY seat_no,env", TenantContext.tenantId(), TenantContext.storeId(), roomId);
    }

    public Map<String, Object> room(Long roomId) {
        List<Map<String, Object>> rows = jdbc.queryForList("SELECT id,name,seat_count AS seatCount FROM bt_room WHERE id=? AND tenant_id=? AND store_id=? AND deleted_at IS NULL", roomId, TenantContext.tenantId(), TenantContext.storeId());
        if (rows.isEmpty()) throw new BusinessException(ErrorCode.NOT_FOUND, "牌桌不存在");
        return rows.get(0);
    }

    public String ensureSeatCode(Long roomId, Integer seatNo, String env) {
        Map<String, Object> room = room(roomId);
        int seatCount = ((Number) room.get("seatCount")).intValue();
        if (seatNo == null || seatNo < 1 || seatNo > seatCount) throw new BusinessException(ErrorCode.BAD_REQUEST, "座位号超出范围");
        String e = normalizeEnv(env);
        String url = seatUrl(roomId, seatNo);
        jdbc.update("INSERT INTO bt_seat_qrcode(tenant_id,store_id,room_id,seat_no,env,qr_url) VALUES(?,?,?,?,?,?) " +
                        "ON DUPLICATE KEY UPDATE qr_url=VALUES(qr_url),updated_at=NOW(3)",
                TenantContext.tenantId(), TenantContext.storeId(), roomId, seatNo, e, url);
        return url;
    }

    public String normalizeEnv(String env) {
        String e = env == null || env.isBlank() ? defaultEnv : env.trim().toLowerCase();
        if (!e.matches("[a-z0-9-]{1,20}")) throw new BusinessException(ErrorCode.BAD_REQUEST, "非法环境标识");
        return e;
    }

    public String getDefaultEnv() { return defaultEnv; }

    public byte[] png(String content, int size) {
        String cacheKey = size + ":" + content;
        long now = System.currentTimeMillis();
        CachedPng cached = pngCache.get(cacheKey);
        if (cached != null && cached.expiresAt() > now) return cached.bytes();
        byte[] bytes = renderPng(content, size);
        if (pngCache.size() >= PNG_CACHE_MAX) {
            pngCache.entrySet().removeIf(entry -> entry.getValue().expiresAt() <= now);
            if (pngCache.size() >= PNG_CACHE_MAX) pngCache.clear();
        }
        pngCache.put(cacheKey, new CachedPng(bytes, now + PNG_CACHE_TTL_MS));
        return bytes;
    }

    private byte[] renderPng(String content, int size) {
        try {
            Map<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
            hints.put(EncodeHintType.ERROR_CORRECTION, ErrorCorrectionLevel.M);
            hints.put(EncodeHintType.MARGIN, 1);
            BitMatrix matrix = new MultiFormatWriter().encode(content, BarcodeFormat.QR_CODE, size, size, hints);
            BufferedImage image = new BufferedImage(matrix.getWidth(), matrix.getHeight(), BufferedImage.TYPE_INT_RGB);
            for (int x = 0; x < matrix.getWidth(); x++)
                for (int y = 0; y < matrix.getHeight(); y++)
                    image.setRGB(x, y, matrix.get(x, y) ? 0xFF000000 : 0xFFFFFFFF);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            ImageIO.write(image, "PNG", out);
            return out.toByteArray();
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "二维码生成失败");
        }
    }
}
