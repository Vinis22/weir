CREATE TABLE rate_limit_events (
  id BIGSERIAL PRIMARY KEY,
  tenant_id VARCHAR(60) NOT NULL,
  status_code INT NOT NULL,
  remaining_tokens INT NOT NULL,
  created_at TIMESTAMPTZ NOT NULL DEFAULT NOW()
);
