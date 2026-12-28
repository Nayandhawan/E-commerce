CREATE TABLE payment_attempts (
  id                 BIGINT       NOT NULL AUTO_INCREMENT,
  gateway_order_id   VARCHAR(255) NOT NULL,
  gateway_payment_id VARCHAR(255) DEFAULT NULL,
  order_id           BIGINT       NOT NULL,
  user_id            BIGINT       NOT NULL,
  amount_in_paise    BIGINT       NOT NULL,
  status             VARCHAR(20)  NOT NULL,
  refund_reason      VARCHAR(255) DEFAULT NULL,
  refund_id          VARCHAR(255) DEFAULT NULL,
  created_at         DATETIME(6)  DEFAULT NULL,
  PRIMARY KEY (id),
  UNIQUE KEY uk_payment_gateway_order (gateway_order_id),
  UNIQUE KEY uk_payment_gateway_payment (gateway_payment_id),
  KEY idx_payment_order_status (order_id, status),
  KEY idx_payment_status (status)
);

ALTER TABLE cart_items
  ADD COLUMN variant_id    BIGINT       DEFAULT NULL,
  ADD COLUMN variant_label VARCHAR(255) DEFAULT NULL;

ALTER TABLE users
  ADD COLUMN tokens_valid_from DATETIME(6) DEFAULT NULL;
