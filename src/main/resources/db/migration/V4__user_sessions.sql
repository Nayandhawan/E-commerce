-- One row for each signed-in browser. Deleting a row signs that browser out.
CREATE TABLE user_sessions (
  id           BIGINT      NOT NULL AUTO_INCREMENT,
  user_id      BIGINT      NOT NULL,
  refreshes    INT         NOT NULL,
  refreshed_at DATETIME(6) NOT NULL,
  expires_at   DATETIME(6) NOT NULL,
  created_at   DATETIME(6) NOT NULL,
  PRIMARY KEY (id),
  KEY idx_session_user (user_id),
  KEY idx_session_expires (expires_at),
  CONSTRAINT fk_session_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE
);
