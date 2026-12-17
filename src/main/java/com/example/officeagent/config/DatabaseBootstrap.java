package com.example.officeagent.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.stereotype.Component;

/**
 * 启动校验 MySQL 主数据表；若缺表则补跑 schema，若表空则补跑 data-org。
 */
@Component
@Order(1)
public class DatabaseBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseBootstrap.class);

    private final JdbcTemplate jdbcTemplate;

    public DatabaseBootstrap(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!tableExists("dept")) {
            log.warn("未检测到 dept 表，补跑 schema.sql …");
            runScript("schema.sql", true);
        }
        if (!tableExists("dept") || !tableExists("employee") || !tableExists("product")) {
            throw new IllegalStateException(
                    "MySQL 初始化失败：缺少主数据表。请先在 MySQL 执行 sql/mysql-schema.sql 建库建表，"
                            + "确认 application.properties 中库名/账号密码正确（默认 office_agent / root / 123456）。");
        }

        long depts = countSafe("dept");
        long emps = countSafe("employee");
        long products = countSafe("product");
        log.info("MySQL 主数据检查：dept={}, employee={}, product={}", depts, emps, products);

        if (depts == 0 || emps == 0 || products == 0) {
            log.warn("主数据为空，补跑 data-org.sql …");
            runScript("data-org.sql", true);
            log.info("主数据补齐后：dept={}, employee={}, product={}",
                    countSafe("dept"), countSafe("employee"), countSafe("product"));
        }

        ensureOpsTables();
    }

    /** 兼容已有库：补建 P0 运营表 */
    private void ensureOpsTables() {
        if (!tableExists("office_task") || !tableExists("approval_request") || !tableExists("generated_report")
                || !tableExists("chat_memory") || !tableExists("notification") || !tableExists("knowledge_doc")) {
            log.info("补齐实战运营表（待办/审批/汇报/会话记忆/通知/知识库）…");
            runScript("schema.sql", true);
        }
        ensureColumn("calendar_event", "feishu_event_id",
                "ALTER TABLE calendar_event ADD COLUMN feishu_event_id VARCHAR(64) NULL");
    }

    private void ensureColumn(String table, String column, String alterSql) {
        try {
            Long cnt = jdbcTemplate.queryForObject("""
                    SELECT COUNT(1) FROM INFORMATION_SCHEMA.COLUMNS
                    WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = ? AND COLUMN_NAME = ?
                    """, Long.class, table, column);
            if (cnt == null || cnt == 0) {
                log.info("补列 {}.{}", table, column);
                jdbcTemplate.execute(alterSql);
            }
        } catch (Exception e) {
            log.warn("补列 {}.{} 跳过: {}", table, column, e.getMessage());
        }
    }

    private void runScript(String classpathLocation, boolean continueOnError) {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator();
        populator.addScript(new ClassPathResource(classpathLocation));
        populator.setContinueOnError(continueOnError);
        populator.setSeparator(";");
        populator.setSqlScriptEncoding("UTF-8");
        populator.execute(jdbcTemplate.getDataSource());
    }

    private boolean tableExists(String tableName) {
        Long cnt = jdbcTemplate.queryForObject("""
                SELECT COUNT(1)
                FROM INFORMATION_SCHEMA.TABLES
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = ?
                """, Long.class, tableName);
        return cnt != null && cnt > 0;
    }

    private long countSafe(String table) {
        try {
            Long c = jdbcTemplate.queryForObject("SELECT COUNT(1) FROM " + table, Long.class);
            return c == null ? 0 : c;
        } catch (Exception e) {
            return -1;
        }
    }
}
