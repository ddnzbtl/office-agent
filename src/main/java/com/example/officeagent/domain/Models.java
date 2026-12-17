package com.example.officeagent.domain;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public final class Models {

    private Models() {
    }

    public record Employee(
            Long id,
            String empNo,
            String name,
            String title,
            Long deptId,
            String deptName,
            String email,
            String feishuOpenId,
            String phone,
            String roleCode,
            String status
    ) {
    }

    public record Dept(Long id, String code, String name, Long parentId, String region) {
    }

    public record Product(Long id, String sku, String name, String category, BigDecimal unitPrice) {
    }

    public record SalesOrder(
            Long id,
            String orderNo,
            String region,
            BigDecimal amount,
            LocalDate orderDate,
            String productName,
            String salesPerson,
            String customerName,
            String status
    ) {
    }

    public record RegionSummary(String region, BigDecimal totalAmount, long orderCount) {
    }

    public record ProductRank(String productName, String category, BigDecimal totalAmount, long orderCount) {
    }

    public record MonthTrend(String month, BigDecimal totalAmount, long orderCount) {
    }

    public record CalendarEventView(
            Long id,
            String title,
            LocalDateTime startTime,
            LocalDateTime endTime,
            String organizerName,
            String attendees,
            String location,
            String status
    ) {
    }

    public record OutboundMessageView(
            Long id,
            String channel,
            String receiverRaw,
            String receiverResolved,
            String subject,
            String content,
            String status,
            String sessionId,
            boolean mockFlag,
            LocalDateTime createdAt
    ) {
    }

    public record SessionView(
            String sessionId,
            String userEmpNo,
            String title,
            int messageCount,
            String lastTools,
            LocalDateTime updatedAt
    ) {
    }

    public record DashboardStats(
            long employeeCount,
            long deptCount,
            long productCount,
            long salesOrderCount,
            BigDecimal salesAmountYtd,
            long knowledgeDocCount,
            long outboundMessageCount,
            long toolStepCount,
            long sessionCount,
            long openTaskCount,
            long pendingApprovalCount,
            long reportCount,
            List<RegionSummary> regionRanking,
            List<MonthTrend> recentTrend,
            Map<String, Long> toolUsage
    ) {
    }

    public record OfficeTaskView(
            Long id,
            String title,
            String description,
            String assigneeEmpNo,
            String assigneeName,
            String creatorEmpNo,
            String priority,
            String status,
            LocalDate dueDate,
            LocalDateTime createdAt
    ) {
    }

    public record ApprovalView(
            Long id,
            String bizType,
            String title,
            BigDecimal amount,
            String detail,
            String applicantEmpNo,
            String applicantName,
            String approverEmpNo,
            String approverName,
            String status,
            LocalDateTime createdAt
    ) {
    }

    public record ReportView(
            Long id,
            String reportNo,
            String title,
            String reportType,
            String periodMonth,
            String region,
            String contentMd,
            String creatorEmpNo,
            LocalDateTime createdAt
    ) {
    }

    public record NotificationView(
            Long id,
            String userEmpNo,
            String type,
            String title,
            String body,
            boolean readFlag,
            String refType,
            String refId,
            LocalDateTime createdAt
    ) {
    }

    public record KnowledgeDocView(
            Long id,
            String docKey,
            String title,
            String sourceType,
            String status,
            String uploadedBy,
            LocalDateTime updatedAt
    ) {
    }

    public record ArtifactView(
            Long id,
            String artifactNo,
            String kind,
            String title,
            String fileName,
            String mimeType,
            String relPath,
            String sourceReportNo,
            String metaJson,
            String creatorEmpNo,
            LocalDateTime createdAt
    ) {
    }
}
