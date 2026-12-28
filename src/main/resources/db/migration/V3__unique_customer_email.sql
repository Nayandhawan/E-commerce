-- If this fails, two accounts share an email. Find them with:
--   SELECT email, COUNT(*) FROM users GROUP BY email HAVING COUNT(*) > 1;
-- Change one of them, run "DELETE FROM flyway_schema_history WHERE success = 0", then start the app again.
ALTER TABLE users ADD CONSTRAINT uk_users_email UNIQUE (email);
