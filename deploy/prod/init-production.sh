#!/usr/bin/env bash
# One-time production initialization for SOMTOP.
# Run as root on the ECS after Flyway has applied V1-V37 to a FRESH somtop_prod DB.
# It disables demo staff/platform accounts, removes demo business rows, creates
# production staff/platform accounts and writes credentials to a root-only file.
set -euo pipefail

if [[ "${CONFIRM:-}" != "YES" ]]; then
  echo "Refusing to run without CONFIRM=YES on a fresh somtop_prod database." >&2
  exit 1
fi
DB_NAME="${DB_NAME:-somtop_prod}"
if [[ "$DB_NAME" != "somtop_prod" ]]; then
  echo "Refusing DB_NAME=$DB_NAME; this initializer only targets somtop_prod." >&2
  exit 1
fi
if ! command -v htpasswd >/dev/null 2>&1; then
  echo "htpasswd is required (apt-get install -y apache2-utils)." >&2
  exit 1
fi
if ! command -v openssl >/dev/null 2>&1; then echo "openssl is required." >&2; exit 1; fi

count() { mysql -uroot -N -e "SELECT COUNT(*) FROM \`$DB_NAME\`.\`$1\`"; }
# The seed DB is recognisable by the known demo accounts and demo customer.
if [[ "$(count id_customer)" != "1" || "$(mysql -uroot -N -e "SELECT COUNT(*) FROM \`$DB_NAME\`.id_user WHERE username IN ('admin','dealer','manager')")" -lt 3 ]]; then
  echo "Refusing: this does not look like the fresh seeded somtop_prod database." >&2
  exit 1
fi

random_password() {
  local p
  while :; do
    p="$(openssl rand -base64 40 | tr -dc 'A-Za-z0-9' | head -c 20)"
    [[ "$p" =~ [A-Z] && "$p" =~ [a-z] && "$p" =~ [0-9] ]] && { printf '%s' "$p"; return; }
  done
}
hash_password() { htpasswd -bnBC 10 '' "$1" | cut -d: -f2; }

OWNER_USER="${OWNER_USER:-somtop_owner}"
MANAGER_USER="${MANAGER_USER:-somtop_manager}"
DEALER_USER="${DEALER_USER:-somtop_dealer}"
PLATFORM_USER="${PLATFORM_USER:-somtop_platform}"
OWNER_PASSWORD="${OWNER_PASSWORD:-$(random_password)}"
MANAGER_PASSWORD="${MANAGER_PASSWORD:-$(random_password)}"
DEALER_PASSWORD="${DEALER_PASSWORD:-$(random_password)}"
PLATFORM_PASSWORD="${PLATFORM_PASSWORD:-$(random_password)}"
PLATFORM_MFA_SECRET="${PLATFORM_MFA_SECRET:-$(openssl rand -hex 16 | tr '0-9a-f' 'A-P' | cut -c1-32)}"
CREDENTIAL_FILE="${CREDENTIAL_FILE:-/root/somtop-prod-credentials.txt}"

OWNER_HASH="$(hash_password "$OWNER_PASSWORD")"
MANAGER_HASH="$(hash_password "$MANAGER_PASSWORD")"
DEALER_HASH="$(hash_password "$DEALER_PASSWORD")"
PLATFORM_HASH="$(hash_password "$PLATFORM_PASSWORD")"

mysql -uroot "$DB_NAME" <<SQL
SET FOREIGN_KEY_CHECKS=0;
-- Remove demo transactional/business data only; keep tenant, store, roles,
-- permissions, catalog/templates/rooms, rank season/tiers and platform plan.
DELETE FROM as_bonus_batch;
DELETE FROM as_debt_log;
DELETE FROM as_debt;
DELETE FROM as_item_batch;
DELETE FROM as_item_log;
DELETE FROM as_player;
DELETE FROM as_points_account;
DELETE FROM as_points_log;
DELETE FROM as_wallet_log;
DELETE FROM as_wallet;
DELETE FROM bt_battle_action;
DELETE FROM bt_battle_clock;
DELETE FROM bt_battle_player;
DELETE FROM bt_battle_table;
DELETE FROM bt_battle;
DELETE FROM bt_dealer_table_assignment;
DELETE FROM bt_mtt_move_plan;
DELETE FROM bt_seat_qrcode;
DELETE FROM bt_work_log;
DELETE FROM id_agreement_sign;
DELETE FROM id_customer_store;
DELETE FROM id_customer;
DELETE FROM mk_gift_redeem;
DELETE FROM mk_gift_voucher;
DELETE FROM mk_notice;
DELETE FROM od_order_item;
DELETE FROM od_order;
DELETE FROM pf_audit;
DELETE FROM pf_billing;
DELETE FROM pm_payment;
DELETE FROM pm_recharge;
DELETE FROM pm_refund;
DELETE FROM rk_score_log;
DELETE FROM sys_audit_log;
DELETE FROM sys_idempotency;
DELETE FROM sys_outbox;

-- Disable demo staff/platform credentials; never delete them so audit history remains.
UPDATE id_user SET status=0 WHERE tenant_id=1 AND username IN ('admin','manager','dealer','hzmm');
UPDATE pf_user SET status=0 WHERE username IN ('platform','hzmm');

-- Create fresh production staff accounts bound to existing built-in roles.
INSERT INTO id_user(tenant_id,username,password_hash,nickname,phone,status)
VALUES (1,'${OWNER_USER}','${OWNER_HASH}','生产老板','13800001001',1);
INSERT INTO id_membership(tenant_id,store_id,user_id,role_id,display_name,status)
SELECT 1,11,u.id,r.id,'生产老板',1 FROM id_user u JOIN id_role r ON r.tenant_id=1 AND r.store_id=11 AND r.role_key='OWNER' WHERE u.username='${OWNER_USER}';
INSERT INTO id_user(tenant_id,username,password_hash,nickname,phone,status)
VALUES (1,'${MANAGER_USER}','${MANAGER_HASH}','生产店长','13800001002',1);
INSERT INTO id_membership(tenant_id,store_id,user_id,role_id,display_name,status)
SELECT 1,11,u.id,r.id,'生产店长',1 FROM id_user u JOIN id_role r ON r.tenant_id=1 AND r.store_id=11 AND r.role_key='MANAGER' WHERE u.username='${MANAGER_USER}';
INSERT INTO id_user(tenant_id,username,password_hash,nickname,phone,status)
VALUES (1,'${DEALER_USER}','${DEALER_HASH}','生产荷官','13800001003',1);
INSERT INTO id_membership(tenant_id,store_id,user_id,role_id,display_name,status)
SELECT 1,11,u.id,r.id,'生产荷官',1 FROM id_user u JOIN id_role r ON r.tenant_id=1 AND r.store_id=11 AND r.role_key='DEALER' WHERE u.username='${DEALER_USER}';

INSERT INTO pf_user(username,password_hash,name,phone,status,mfa_secret)
VALUES ('${PLATFORM_USER}','${PLATFORM_HASH}','生产平台管理员','13800001004',1,'${PLATFORM_MFA_SECRET}');
SET FOREIGN_KEY_CHECKS=1;
SQL

umask 077
cat > "$CREDENTIAL_FILE" <<CRED
SOMTOP production credentials (root-only; do not commit or share publicly)
Generated: $(date '+%Y-%m-%d %H:%M:%S %Z')
Management URL: https://manager.shangshui.online/
Platform URL:   https://platform.shangshui.online/
Tenant code:    somtop
Store id:       11

Owner:    ${OWNER_USER}
Password: ${OWNER_PASSWORD}
Manager:  ${MANAGER_USER}
Password: ${MANAGER_PASSWORD}
Dealer:   ${DEALER_USER}
Password: ${DEALER_PASSWORD}

Platform: ${PLATFORM_USER}
Password: ${PLATFORM_PASSWORD}
MFA secret: ${PLATFORM_MFA_SECRET}
MFA URI: otpauth://totp/SOMTOP%20Platform:${PLATFORM_USER}?secret=${PLATFORM_MFA_SECRET}&issuer=SOMTOP&algorithm=SHA1&digits=6&period=30
CRED
chmod 600 "$CREDENTIAL_FILE"
echo "Production initialized. Credentials written to $CREDENTIAL_FILE (0600)."
