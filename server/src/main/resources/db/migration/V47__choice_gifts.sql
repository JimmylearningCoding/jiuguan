ALTER TABLE mk_gift ADD COLUMN choice_json JSON NULL;
ALTER TABLE mk_gift_voucher ADD COLUMN choice_json JSON NULL, ADD COLUMN selected_json JSON NULL;
