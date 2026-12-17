package com.somtop.modules.battle.api;

import com.somtop.common.api.ApiResult;
import com.somtop.common.api.ErrorCode;
import com.somtop.common.exception.BusinessException;
import com.somtop.modules.battle.application.BattleClockDisplayService;
import com.somtop.modules.battle.application.BattleClockDisplayService.Snapshot;
import com.somtop.modules.battle.application.BattleClockPairingService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@RestController
@RequestMapping("/api/v1")
public class BattleClockDisplayController {
    private final BattleClockDisplayService displays;
    private final BattleClockPairingService pairing;
    public record PairRequest(String code) {}
    private record Viewer(String token, Long battleId, long stageEndsAt) {}
    private final Map<SseEmitter, Viewer> viewers = new ConcurrentHashMap<>();
    private final Set<Long> changedBattles = ConcurrentHashMap.newKeySet();

    public BattleClockDisplayController(BattleClockDisplayService displays, BattleClockPairingService pairing) {
        this.displays = displays;
        this.pairing = pairing;
    }

    @PostMapping("/rooms/{id}/clock-display")
    public ApiResult<String> link(@PathVariable long id,
                                  @RequestParam(defaultValue = "false") boolean rotate,
                                  HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResult.ok(displays.link(id, rotate));
    }

    @PostMapping("/rooms/{id}/clock-display/pairing")
    public ApiResult<BattleClockPairingService.Pairing> issuePairing(@PathVariable long id,
                                                                    HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResult.ok(pairing.issue(id));
    }

    @PostMapping("/clock-display/pair")
    public ApiResult<String> pair(@RequestBody PairRequest body, HttpServletRequest request,
                                   HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return ApiResult.ok(pairing.claim(body.code(), request.getRemoteAddr()));
    }

    @GetMapping("/clock-display")
    public Snapshot snapshot(@RequestHeader(value = "X-Display-Token", required = false) String token,
                             HttpServletResponse response) {
        response.setHeader("Cache-Control", "no-store");
        return displays.snapshot(token);
    }

    @GetMapping(value = "/clock-display/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(@RequestHeader(value = "X-Display-Token", required = false) String token,
                             HttpServletResponse response) throws IOException {
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Accel-Buffering", "no");
        Snapshot initial = displays.snapshot(token);
        SseEmitter emitter = new SseEmitter(0L);
        emitter.onCompletion(() -> viewers.remove(emitter));
        emitter.onError(error -> viewers.remove(emitter));
        emitter.onTimeout(() -> viewers.remove(emitter));
        emitter.send(SseEmitter.event().name("snapshot").data(initial));
        synchronized (viewers) {
            if (viewers.size() >= 100) throw new BusinessException(ErrorCode.RATE_LIMITED, "电视连接数已满");
            viewers.put(emitter, viewer(token, initial));
        }
        return emitter;
    }

    void clockChanged(Long battleId) {
        changedBattles.add(battleId);
    }

    @Scheduled(fixedDelay = 75)
    public void publishCommands() {
        long now = System.currentTimeMillis();
        if (changedBattles.isEmpty() && viewers.values().stream().noneMatch(viewer -> viewer.stageEndsAt() <= now)) return;
        Set<Long> batch = Set.copyOf(changedBattles);
        changedBattles.removeAll(batch);
        publish(batch);
    }

    @Scheduled(fixedDelay = 2000)
    public void refreshDisplays() {
        publish(null);
    }

    private void publish(Set<Long> changed) {
        Map<String, Snapshot> snapshots = new HashMap<>();
        long now = System.currentTimeMillis();
        viewers.forEach((emitter, viewer) -> {
            if (changed != null && viewer.stageEndsAt() > now
                    && (viewer.battleId() == null || !changed.contains(viewer.battleId()))) return;
            try {
                Snapshot snapshot = snapshots.computeIfAbsent(viewer.token(), displays::snapshot);
                emitter.send(SseEmitter.event().name("snapshot").data(snapshot));
                viewers.replace(emitter, viewer, viewer(viewer.token(), snapshot));
            } catch (BusinessException e) {
                close(emitter, e.errorCode() == ErrorCode.NOT_FOUND ? "invalid" : "unavailable");
            } catch (IOException | IllegalStateException e) {
                viewers.remove(emitter);
                emitter.complete();
            } catch (RuntimeException e) {
                close(emitter, "unavailable");
            }
        });
    }

    private static Viewer viewer(String token, Snapshot snapshot) {
        var clock = snapshot.clock();
        long stageEndsAt = clock != null && "RUNNING".equals(clock.phase())
                ? snapshot.sampledAtMs() + clock.remainingMs() : Long.MAX_VALUE;
        return new Viewer(token, clock == null ? null : clock.battleId(), stageEndsAt);
    }

    private void close(SseEmitter emitter, String event) {
        viewers.remove(emitter);
        try { emitter.send(SseEmitter.event().name(event).data("{}")); }
        catch (IOException | IllegalStateException ignored) { /* Viewer already disconnected. */ }
        emitter.complete();
    }
}
