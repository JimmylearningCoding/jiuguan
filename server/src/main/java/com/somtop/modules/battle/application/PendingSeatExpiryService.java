package com.somtop.modules.battle.application;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

/** Release unpaid QR reservations after five minutes, independently of any open H5 page. */
@Service
public class PendingSeatExpiryService {
    public static final int HOLD_SECONDS = 300;
    private final JdbcTemplate jdbc;

    public PendingSeatExpiryService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @Scheduled(fixedDelay = 5000)
    public void releaseExpired() {
        jdbc.update("UPDATE bt_battle_player p JOIN bt_battle b ON b.id=p.battle_id " +
                "AND b.tenant_id=p.tenant_id AND b.store_id=p.store_id " +
                "SET p.table_id=NULL,p.seat_no=NULL,p.status=4,p.ticket_status='EXPIRED'," +
                "p.updated_at=NOW(3),p.version=p.version+1 " +
                "WHERE p.status=5 AND p.deleted_at IS NULL AND b.status=1 AND b.deleted_at IS NULL " +
                "AND COALESCE(p.seated_at,p.created_at)<=DATE_SUB(NOW(3), INTERVAL 300 SECOND)");
    }
}
