CREATE DATABASE langchain4j_demo
  CHARACTER SET utf8mb4 COLLATE utf8mb4_unicode_ci;

USE langchain4j_demo;

CREATE TABLE IF NOT EXISTS model_config (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    name VARCHAR(100) NOT NULL,
    base_url VARCHAR(500) NOT NULL,
    api_key VARCHAR(500) NOT NULL,
    model_name VARCHAR(200) NOT NULL,
    temperature DECIMAL(3, 2) NOT NULL DEFAULT 0.70,
    max_tokens INT NULL DEFAULT NULL,
    system_prompt VARCHAR(2000) NULL DEFAULT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

-- 已有数据库升级：
-- ALTER TABLE model_config ADD COLUMN system_prompt VARCHAR(2000) NULL AFTER max_tokens;
-- ALTER TABLE chat_message ADD COLUMN stopped TINYINT(1) NOT NULL DEFAULT 0 AFTER duration_ms;

CREATE TABLE IF NOT EXISTS conversation (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    title VARCHAR(255) NOT NULL,
    model_config_id BIGINT NOT NULL,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_conversation_updated_at (updated_at),
    INDEX idx_conversation_model_config_id (model_config_id),
    CONSTRAINT fk_conversation_model FOREIGN KEY (model_config_id) REFERENCES model_config (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS chat_message (
    id BIGINT PRIMARY KEY AUTO_INCREMENT,
    conversation_id BIGINT NOT NULL,
    role VARCHAR(20) NOT NULL,
    content LONGTEXT NOT NULL,
    input_tokens INT NULL,
    output_tokens INT NULL,
    duration_ms BIGINT NULL,
    stopped TINYINT(1) NOT NULL DEFAULT 0,
    created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_chat_message_conversation_id (conversation_id, id),
    CONSTRAINT fk_message_conversation FOREIGN KEY (conversation_id) REFERENCES conversation (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_unicode_ci;
