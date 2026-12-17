package com.example.officeagent.service;

import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.Models.Product;
import com.example.officeagent.repository.OfficeRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.Random;

/**
 * 启动时按配置批量生成销售订单，默认约 12 个月 × 60 单 ≈ 720 条。
 * 依赖 {@link com.example.officeagent.config.DatabaseBootstrap} 先完成表结构与主数据。
 */
@Component
@Order(2)
public class SalesDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(SalesDataSeeder.class);
    private static final String[] REGIONS = {"华东", "华北", "华南"};
    private static final String[] CUSTOMERS = {
            "星河科技", "云启网络", "智造工场", "海纳数据", "磐石金融",
            "青橙零售", "北辰能源", "南山医疗", "通达物流", "凌云教育",
            "华信地产", "锐思汽车", "飞扬传媒", "安达安防", "卓远咨询"
    };

    private final OfficeRepository repository;
    private final OfficeAgentProperties properties;
    private final JdbcTemplate jdbcTemplate;

    public SalesDataSeeder(OfficeRepository repository,
                           OfficeAgentProperties properties,
                           JdbcTemplate jdbcTemplate) {
        this.repository = repository;
        this.properties = properties;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!tableExists("employee") || !tableExists("dept") || !tableExists("product")) {
            log.error("主数据表不完整，跳过销售 Seeder。请先执行 sql/mysql-schema.sql。");
            return;
        }

        long existing = repository.count("sales_order");
        if (existing > 0) {
            log.info("销售订单已存在 {} 条，跳过 Seeder", existing);
            return;
        }

        List<Product> products = repository.listProducts();
        if (products.isEmpty()) {
            log.warn("产品主数据为空，无法生成销售订单");
            return;
        }

        int months = properties.getSeed().getSalesMonths();
        int perMonth = properties.getSeed().getOrdersPerMonth();
        YearMonth end = YearMonth.of(2026, 7);
        int seq = 1;
        Random random = new Random(20260722);

        for (int m = months - 1; m >= 0; m--) {
            YearMonth ym = end.minusMonths(m);
            for (int i = 0; i < perMonth; i++) {
                String region = REGIONS[random.nextInt(REGIONS.length)];
                List<Long> empIds = repository.listSalesEmpIdsByRegion(region);
                if (empIds.isEmpty()) {
                    empIds = repository.listSalesEmpIdsByRegion("ALL");
                }
                if (empIds.isEmpty()) {
                    log.warn("区域 {} 无可用销售人员，停止 Seeder", region);
                    return;
                }
                long empId = empIds.get(random.nextInt(empIds.size()));
                Product product = products.get(random.nextInt(products.size()));
                int day = 1 + random.nextInt(ym.lengthOfMonth());
                LocalDate date = ym.atDay(day);
                BigDecimal amount = product.unitPrice()
                        .multiply(BigDecimal.valueOf(0.6 + random.nextDouble() * 1.8))
                        .setScale(2, RoundingMode.HALF_UP);
                if (ym.getMonthValue() == 7 || ym.getMonthValue() >= 10) {
                    amount = amount.multiply(BigDecimal.valueOf(1.15)).setScale(2, RoundingMode.HALF_UP);
                }
                String orderNo = String.format("SO%s%04d", ym.toString().replace("-", ""), seq++);
                String customer = CUSTOMERS[random.nextInt(CUSTOMERS.length)];
                String status = random.nextDouble() < 0.92 ? "PAID" : "REFUND";
                repository.insertSalesOrder(orderNo, region, amount, date, product.id(), empId, customer, status);
            }
        }

        log.info("销售订单 Seeder 完成，共生成 {} 条（{} 个月 × 约 {} 单/月）",
                repository.count("sales_order"), months, perMonth);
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
}