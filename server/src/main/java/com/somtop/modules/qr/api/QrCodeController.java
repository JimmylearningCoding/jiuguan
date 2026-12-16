package com.somtop.modules.qr.api;

import com.somtop.common.api.ApiResult;
import com.somtop.modules.qr.application.QrCodeService;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

@RestController
@RequestMapping("/api/v1/admin/qrcodes")
public class QrCodeController {
    private final QrCodeService qr;
    public QrCodeController(QrCodeService qr) { this.qr = qr; }

    @GetMapping(value = "/store", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("@perm.has('store:view')")
    public ResponseEntity<byte[]> store() {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(qr.storePng());
    }

    @GetMapping(value = "/booth", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("@perm.has('battle:view')")
    public ResponseEntity<byte[]> booth(@RequestParam Long boothId) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(qr.boothPng(boothId));
    }

    @GetMapping("/booth/link")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<Map<String, String>> boothLink(@RequestParam Long boothId) {
        return ApiResult.ok(Map.of("url", qr.boothUrl(boothId)));
    }

    @GetMapping(value = "/seat", produces = MediaType.IMAGE_PNG_VALUE)
    @PreAuthorize("@perm.has('battle:view')")
    public ResponseEntity<byte[]> seat(@RequestParam Long roomId, @RequestParam Integer seatNo,
                                        @RequestParam(required = false) String env) {
        return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(qr.seatPng(roomId, seatNo));
    }

    @PostMapping("/seat")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<Map<String, String>> generateSeat(@RequestParam Long roomId, @RequestParam Integer seatNo,
                                                        @RequestParam(required = false) String env) {
        return ApiResult.ok(Map.of("url", qr.ensureSeatCode(roomId, seatNo, env)));
    }

    @GetMapping("/room/{roomId}/seats")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<Map<String, Object>> roomSeats(@PathVariable Long roomId, @RequestParam(required = false) String env) {
        return ApiResult.ok(qr.roomSeatCodes(roomId, env));
    }

    @PostMapping("/room/{roomId}/generate")
    @PreAuthorize("@perm.has('battle:create')")
    public ApiResult<List<Map<String, Object>>> generateRoom(@PathVariable Long roomId, @RequestParam(required = false) String env) {
        return ApiResult.ok(qr.generateRoom(roomId, env));
    }

    @GetMapping("/seats")
    @PreAuthorize("@perm.has('battle:view')")
    public ApiResult<List<Map<String, Object>>> seats(@RequestParam Long roomId) {
        return ApiResult.ok(qr.listSeatCodes(roomId));
    }

    @GetMapping(value = "/room/{roomId}/zip", produces = "application/zip")
    @PreAuthorize("@perm.has('battle:view')")
    public void roomZip(@PathVariable Long roomId, @RequestParam(required = false) String env,
                        HttpServletResponse response) throws Exception {
        Map<String, Object> room = qr.room(roomId);
        int count = ((Number) room.get("seatCount")).intValue();
        String e = qr.normalizeEnv(env);
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes)) {
            for (int seat = 1; seat <= count; seat++) {
                qr.ensureSeatCode(roomId, seat, e);
                byte[] png = qr.seatPng(roomId, seat);
                zip.putNextEntry(new ZipEntry("room-" + roomId + "-seat-" + seat + ".png"));
                zip.write(png);
                zip.closeEntry();
            }
        }
        response.setContentType("application/zip");
        response.setHeader("Content-Disposition", "attachment; filename=room-" + roomId + "-qrcodes.zip");
        response.getOutputStream().write(bytes.toByteArray());
    }
}
