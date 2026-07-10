CREATE TABLE ai_request_log (
  id BIGINT PRIMARY KEY,
  user_id BIGINT NOT NULL,
  ip VARCHAR(64),
  scene VARCHAR(64) NOT NULL,
  question_id BIGINT,
  submission_id BIGINT,
  provider VARCHAR(64),
  model_name VARCHAR(128),
  prompt_tokens INT DEFAULT 0,
  completion_tokens INT DEFAULT 0,
  total_tokens INT DEFAULT 0,
  status VARCHAR(32) NOT NULL,
  error_message VARCHAR(512),
  latency_ms BIGINT,
  created_time DATETIME NOT NULL
);
