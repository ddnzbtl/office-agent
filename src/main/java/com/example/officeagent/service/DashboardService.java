package com.example.officeagent.service;

import com.example.officeagent.domain.Models.DashboardStats;
import com.example.officeagent.domain.Models.MonthTrend;
import com.example.officeagent.domain.Models.OutboundMessageView;
import com.example.officeagent.domain.Models.SessionView;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@Service
public class DashboardService {

    private final OfficeRepository repository;

    public DashboardService(OfficeRepository repository) {
        this.repository = repository;
    }

    public DashboardStats stats() {
        int year = LocalDate.now().getYear();
        if (year < 2026) {
            year = 2026;
        }
        long knowledgeDocs = 0;
        try {
            knowledgeDocs = new PathMatchingResourcePatternResolver()
                    .getResources("classpath:knowledge/*.md").length;
        } catch (Exception ignored) {
        }
        List<MonthTrend> trend = repository.recentTrend(6);
        Map<String, Long> toolUsage = repository.toolUsageStats();
        return new DashboardStats(
                repository.count("employee"),
                repository.count("dept"),
                repository.count("product"),
                repository.count("sales_order"),
                repository.ytdAmount(year),
                knowledgeDocs,
                repository.count("outbound_message"),
                repository.count("tool_step_log"),
                repository.count("agent_session"),
                repository.countByStatus("office_task", "status", "OPEN"),
                repository.countByStatus("approval_request", "status", "PENDING"),
                repository.count("generated_report"),
                repository.summarizeByRegion(2026, 7, "全国"),
                trend,
                toolUsage
        );
    }

    public List<OutboundMessageView> recentMessages(int limit) {
        return repository.listOutbound(limit);
    }

    public List<SessionView> recentSessions(int limit) {
        return repository.listSessions(limit);
    }

    public List<Map<String, Object>> recentSteps(int limit) {
        return repository.recentToolSteps(limit);
    }

    public Object recentTasks(int limit) {
        return repository.listOfficeTasks(null, "ALL", limit);
    }

    public Object recentApprovals(int limit) {
        return repository.listApprovals("ALL", limit);
    }

    public Object recentReports(int limit) {
        return repository.listReports(limit);
    }

    public Object recentArtifacts(int limit) {
        return repository.listArtifacts(limit);
    }
}
