-- Store the clinic's payment QR separately from its hospital/booking QR.
ALTER TABLE hospitals ADD COLUMN upi_qr_payload TEXT NOT NULL DEFAULT '';
