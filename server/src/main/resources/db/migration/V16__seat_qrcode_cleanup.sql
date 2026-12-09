-- 删除早期演示座位码（dlr.example.com），真实码由 /api/v1/admin/qrcodes/* 按门店 H5 地址生成
DELETE FROM `bt_seat_qrcode` WHERE `qr_url` LIKE 'https://dlr.example.com/%';
