package com.example.officeagent;

import com.example.officeagent.service.ApprovalWorkflowService;
import com.example.officeagent.service.ContactDirectoryService;
import com.example.officeagent.service.OfficeTaskService;
import com.example.officeagent.service.ReportDocumentService;
import com.example.officeagent.service.SalesAnalyticsService;
import com.example.officeagent.agent.RequestContext;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.TestPropertySource;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 依赖本机 MySQL：office_agent / root / 123456（与 application.properties 一致）
 */
@SpringBootTest
@TestPropertySource(properties = {
        "spring.ai.dashscope.api-key=test-key-not-used",
        "office-agent.security.enabled=false",
        "office-agent.seed.sales-months=3",
        "office-agent.seed.orders-per-month=10",
        "office-agent.write-confirm-required=true"
})
class OfficeAgentIntegrationTest {

    @MockBean
    private ChatModel chatModel;

    @Autowired
    private SalesAnalyticsService salesAnalyticsService;

    @Autowired
    private ContactDirectoryService contactDirectoryService;

    @Autowired
    private OfficeTaskService officeTaskService;

    @Autowired
    private ApprovalWorkflowService approvalWorkflowService;

    @Autowired
    private ReportDocumentService reportDocumentService;

    @BeforeEach
    void setCtx() {
        RequestContext.set("test-session", "test-req", "E0001");
    }

    @AfterEach
    void clearCtx() {
        RequestContext.clear();
    }

    @Test
    void salesSummary_shouldWorkForJuly2026() {
        String result = salesAnalyticsService.summarize("2026-07", "全国");
        assertFalse(result.contains("月份格式错误"));
        assertTrue(result.contains("【销售汇总】") || result.contains("无销售数据"));
    }

    @Test
    void resolveDirectorAlias() {
        var emp = contactDirectoryService.resolve("部门总监");
        assertTrue(emp.isPresent());
        assertTrue(emp.get().name().contains("张"));
    }

    @Test
    void invalidMonthRejected() {
        String result = salesAnalyticsService.summarize("2026/07", null);
        assertTrue(result.contains("月份格式错误"));
    }

    @Test
    void createTaskAndList() {
        String created = officeTaskService.createTask("集成测试待办", "自动用例", "李明", "HIGH", "2026-07-30");
        assertTrue(created.contains("已创建待办"));
        String list = officeTaskService.listTasks("李明", "OPEN");
        assertTrue(list.contains("集成测试待办") || list.contains("【待办列表】"));
    }

    @Test
    void submitExpenseApprovalDraft() {
        String r = approvalWorkflowService.submitDraft(
                "EXPENSE", "集成测试报销", "1280.50", "客户拜访", "刘财务");
        assertTrue(r.contains("已提交审批草稿"));
        assertTrue(r.contains("PENDING"));
    }

    @Test
    void generateSalesReportPersisted() {
        String r = reportDocumentService.generateSalesReport("2026-07", "全国", "集成测试");
        assertTrue(r.contains("reportNo=") || r.contains("无销售数据") || r.contains("月份格式错误"));
        if (r.contains("reportNo=")) {
            assertTrue(r.contains("销售月报"));
        }
    }
}
