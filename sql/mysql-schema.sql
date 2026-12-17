-- =============================================================================
-- MySQL 建库建表脚本（可在 Navicat / MySQL Workbench / 命令行执行）
-- 账号示例：root / 123456
-- =============================================================================

CREATE DATABASE IF NOT EXISTS office_agent
  DEFAULT CHARACTER SET utf8mb4
  DEFAULT COLLATE utf8mb4_unicode_ci;

USE office_agent;

-- ========== 组织主数据 ==========
CREATE TABLE IF NOT EXISTS dept (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    code        VARCHAR(32)  NOT NULL UNIQUE,
    name        VARCHAR(64)  NOT NULL,
    parent_id   BIGINT       NULL,
    region      VARCHAR(16)  NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS employee (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    emp_no          VARCHAR(32)  NOT NULL UNIQUE,
    name            VARCHAR(64)  NOT NULL,
    title           VARCHAR(64)  NOT NULL,
    dept_id         BIGINT       NOT NULL,
    email           VARCHAR(128) NOT NULL,
    feishu_open_id  VARCHAR(64)  NULL,
    phone           VARCHAR(32)  NULL,
    role_code       VARCHAR(32)  NOT NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    INDEX idx_employee_dept (dept_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS product (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    sku         VARCHAR(32)  NOT NULL UNIQUE,
    name        VARCHAR(64)  NOT NULL,
    category    VARCHAR(32)  NOT NULL,
    unit_price  DECIMAL(12, 2) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ========== 业务数据 ==========
CREATE TABLE IF NOT EXISTS sales_order (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no        VARCHAR(32)  NOT NULL UNIQUE,
    region          VARCHAR(16)  NOT NULL,
    amount          DECIMAL(12, 2) NOT NULL,
    order_date      DATE         NOT NULL,
    product_id      BIGINT       NOT NULL,
    sales_emp_id    BIGINT       NOT NULL,
    customer_name   VARCHAR(64)  NULL,
    status          VARCHAR(16)  NOT NULL DEFAULT 'PAID',
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_sales_order_date (order_date),
    INDEX idx_sales_order_region (region),
    INDEX idx_sales_order_emp (sales_emp_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS calendar_event (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    title             VARCHAR(128) NOT NULL,
    start_time        DATETIME     NOT NULL,
    end_time          DATETIME     NOT NULL,
    organizer_emp_id  BIGINT       NOT NULL,
    attendees         VARCHAR(512) NULL,
    location          VARCHAR(128) NULL,
    status            VARCHAR(16)  NOT NULL DEFAULT 'CONFIRMED',
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_calendar_time (start_time, end_time)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

-- ========== Agent 审计与触达 ==========
CREATE TABLE IF NOT EXISTS outbound_message (
    id                 BIGINT AUTO_INCREMENT PRIMARY KEY,
    channel            VARCHAR(16)  NOT NULL,
    receiver_raw       VARCHAR(128) NOT NULL,
    receiver_resolved  VARCHAR(128) NULL,
    subject            VARCHAR(256) NULL,
    content            LONGTEXT     NULL,
    status             VARCHAR(16)  NOT NULL,
    session_id         VARCHAR(64)  NULL,
    request_id         VARCHAR(64)  NULL,
    mock_flag          TINYINT(1)   NOT NULL DEFAULT 1,
    created_at         TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_outbound_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_session (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_id      VARCHAR(64)  NOT NULL UNIQUE,
    user_emp_no     VARCHAR(32)  NULL,
    title           VARCHAR(256) NULL,
    message_count   INT          NOT NULL DEFAULT 0,
    last_tools      VARCHAR(256) NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS tool_step_log (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_id      VARCHAR(64)  NOT NULL,
    request_id      VARCHAR(64)  NOT NULL,
    step_index      INT          NOT NULL,
    tool_name       VARCHAR(64)  NOT NULL,
    params_summary  VARCHAR(512) NULL,
    duration_ms     BIGINT       NULL,
    success         TINYINT(1)   NOT NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_tool_step_session (session_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS agent_message_log (
    id              BIGINT AUTO_INCREMENT PRIMARY KEY,
    session_id      VARCHAR(64)  NOT NULL,
    request_id      VARCHAR(64)  NOT NULL,
    role            VARCHAR(16)  NOT NULL,
    content         LONGTEXT     NULL,
    created_at      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_msg_session (session_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS office_task (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    title             VARCHAR(256) NOT NULL,
    description       TEXT         NULL,
    assignee_emp_no   VARCHAR(32)  NOT NULL,
    creator_emp_no    VARCHAR(32)  NULL,
    priority          VARCHAR(16)  NOT NULL DEFAULT 'MEDIUM',
    status            VARCHAR(16)  NOT NULL DEFAULT 'OPEN',
    due_date          DATE         NULL,
    session_id        VARCHAR(64)  NULL,
    request_id        VARCHAR(64)  NULL,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_task_assignee (assignee_emp_no, status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS approval_request (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    biz_type            VARCHAR(32)  NOT NULL,
    title               VARCHAR(256) NOT NULL,
    amount              DECIMAL(12, 2) NULL,
    detail              TEXT         NULL,
    applicant_emp_no    VARCHAR(32)  NOT NULL,
    approver_emp_no     VARCHAR(32)  NULL,
    status              VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    session_id          VARCHAR(64)  NULL,
    request_id          VARCHAR(64)  NULL,
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    INDEX idx_approval_status (status, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS generated_report (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    report_no         VARCHAR(32)  NOT NULL UNIQUE,
    title             VARCHAR(256) NOT NULL,
    report_type       VARCHAR(32)  NOT NULL DEFAULT 'SALES',
    period_month      VARCHAR(7)   NULL,
    region            VARCHAR(16)  NULL,
    content_md        LONGTEXT     NOT NULL,
    creator_emp_no    VARCHAR(32)  NULL,
    session_id        VARCHAR(64)  NULL,
    request_id        VARCHAR(64)  NULL,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_report_created (created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS generated_artifact (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    artifact_no       VARCHAR(32)  NOT NULL UNIQUE,
    kind              VARCHAR(32)  NOT NULL,
    title             VARCHAR(256) NOT NULL,
    file_name         VARCHAR(256) NOT NULL,
    mime_type         VARCHAR(128) NOT NULL,
    rel_path          VARCHAR(512) NOT NULL,
    source_report_no  VARCHAR(32)  NULL,
    meta_json         TEXT         NULL,
    creator_emp_no    VARCHAR(32)  NULL,
    session_id        VARCHAR(64)  NULL,
    request_id        VARCHAR(64)  NULL,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_artifact_created (created_at),
    INDEX idx_artifact_kind (kind, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS chat_memory (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    conversation_id   VARCHAR(64)  NOT NULL,
    message_type      VARCHAR(32)  NOT NULL,
    content           LONGTEXT     NOT NULL,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_chat_memory_conv (conversation_id, id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS notification (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_emp_no       VARCHAR(32)  NOT NULL,
    type              VARCHAR(32)  NOT NULL,
    title             VARCHAR(256) NOT NULL,
    body              TEXT         NULL,
    read_flag         TINYINT(1)   NOT NULL DEFAULT 0,
    ref_type          VARCHAR(32)  NULL,
    ref_id            VARCHAR(64)  NULL,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    INDEX idx_notif_user (user_emp_no, read_flag, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;

CREATE TABLE IF NOT EXISTS knowledge_doc (
    id                BIGINT AUTO_INCREMENT PRIMARY KEY,
    doc_key           VARCHAR(128) NOT NULL UNIQUE,
    title             VARCHAR(256) NOT NULL,
    content_md        LONGTEXT     NOT NULL,
    source_type       VARCHAR(16)  NOT NULL DEFAULT 'UPLOAD',
    status            VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    uploaded_by       VARCHAR(32)  NULL,
    created_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4;
