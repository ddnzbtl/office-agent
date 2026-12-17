package com.example.officeagent.controller;

import com.example.officeagent.repository.OfficeRepository;
import com.example.officeagent.service.ApprovalFlowDefService;
import com.example.officeagent.service.AuditReplayService;
import com.example.officeagent.service.CrossSystemDataService;
import com.example.officeagent.service.DigitalEmployeeService;
import com.example.officeagent.service.PersonalDashboardService;
import com.example.officeagent.service.PluginRegistryService;
import com.example.officeagent.service.ScenarioPlaybookService;
import com.example.officeagent.service.WhatIfService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/experience")
public class ExperienceController {

    private final WhatIfService whatIfService;
    private final AuditReplayService auditReplayService;
    private final ApprovalFlowDefService approvalFlowDefService;
    private final PluginRegistryService pluginRegistryService;
    private final DigitalEmployeeService digitalEmployeeService;
    private final ScenarioPlaybookService scenarioPlaybookService;
    private final PersonalDashboardService personalDashboardService;
    private final CrossSystemDataService crossSystemDataService;
    private final OfficeRepository officeRepository;

    public ExperienceController(WhatIfService whatIfService,
                                AuditReplayService auditReplayService,
                                ApprovalFlowDefService approvalFlowDefService,
                                PluginRegistryService pluginRegistryService,
                                DigitalEmployeeService digitalEmployeeService,
                                ScenarioPlaybookService scenarioPlaybookService,
                                PersonalDashboardService personalDashboardService,
                                CrossSystemDataService crossSystemDataService,
                                OfficeRepository officeRepository) {
        this.whatIfService = whatIfService;
        this.auditReplayService = auditReplayService;
        this.approvalFlowDefService = approvalFlowDefService;
        this.pluginRegistryService = pluginRegistryService;
        this.digitalEmployeeService = digitalEmployeeService;
        this.scenarioPlaybookService = scenarioPlaybookService;
        this.personalDashboardService = personalDashboardService;
        this.crossSystemDataService = crossSystemDataService;
        this.officeRepository = officeRepository;
    }

    @GetMapping("/whatif")
    public Map<String, Object> whatIf(@RequestParam(defaultValue = "华东") String region,
                                      @RequestParam(defaultValue = "10") double deltaPct,
                                      @RequestParam(defaultValue = "2026-07") String month) {
        return whatIfService.simulate(region, deltaPct, month);
    }

    @GetMapping("/audit/{requestId}")
    public Map<String, Object> auditReplay(@PathVariable String requestId) {
        return auditReplayService.replay(requestId);
    }

    @GetMapping("/flows")
    public List<Map<String, Object>> flows() {
        return approvalFlowDefService.listFlows();
    }

    @PutMapping("/flows/{flowId}")
    public Map<String, Object> saveFlow(@PathVariable String flowId, @RequestBody Map<String, Object> body) {
        String name = body.get("name") == null ? flowId : String.valueOf(body.get("name"));
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> nodes = (List<Map<String, Object>>) body.get("nodes");
        return approvalFlowDefService.save(flowId, name, nodes);
    }

    @GetMapping("/plugins")
    public List<Map<String, Object>> plugins() {
        return pluginRegistryService.list();
    }

    @PostMapping("/plugins/{key}")
    public Map<String, Object> togglePlugin(@PathVariable String key,
                                            @RequestParam boolean enabled) {
        return pluginRegistryService.setEnabled(key, enabled);
    }

    @GetMapping("/digital-employee")
    public Map<String, Object> digitalEmployee() {
        return digitalEmployeeService.get();
    }

    @PutMapping("/digital-employee")
    public Map<String, Object> updateDigitalEmployee(@RequestBody Map<String, String> body) {
        return digitalEmployeeService.update(
                body.get("name"), body.get("title"), body.get("avatar"),
                body.get("motto"), body.get("scope"));
    }

    @GetMapping("/playbook/quarterly")
    public Map<String, Object> playbook() {
        return scenarioPlaybookService.quarterlyBusinessMeeting();
    }

    @GetMapping("/dashboard/favorites")
    public List<Map<String, Object>> favorites(@RequestParam(defaultValue = "E0001") String empNo) {
        return personalDashboardService.listFavorites(empNo);
    }

    @GetMapping("/command-center")
    public Map<String, Object> commandCenter(@RequestParam(defaultValue = "2026") int year,
                                             @RequestParam(defaultValue = "7") int month) {
        Map<String, Object> m = new LinkedHashMap<>();
        var heat = officeRepository.regionHeatmap(year, month);
        m.put("year", year);
        m.put("month", month);
        m.put("heatmap", heat);
        m.put("waterfall", officeRepository.recentToolWaterfall(50));
        m.put("crossSystem", crossSystemDataService.snapshot());
        m.put("employee", digitalEmployeeService.get());
        m.put("trend", officeRepository.recentTrend(6));
        m.put("topCustomers", officeRepository.topCustomers(year, month, 5));
        m.put("topProducts", officeRepository.topProducts(year, month, "全国", 5));

        java.math.BigDecimal total = java.math.BigDecimal.ZERO;
        long orders = 0;
        for (Map<String, Object> r : heat) {
            Object amt = r.get("total_amount");
            if (amt instanceof java.math.BigDecimal bd) total = total.add(bd);
            else if (amt != null) total = total.add(new java.math.BigDecimal(amt.toString()));
            Object oc = r.get("order_cnt");
            if (oc instanceof Number n) orders += n.longValue();
        }
        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("salesTotal", total);
        kpi.put("orderCount", orders);
        kpi.put("regionCount", heat.size());
        kpi.put("avgOrder", orders == 0 ? 0 : total.divide(java.math.BigDecimal.valueOf(orders), 2, java.math.RoundingMode.HALF_UP));
        m.put("kpi", kpi);

        // 简易异常摘要
        java.util.List<String> alerts = new java.util.ArrayList<>();
        if (!heat.isEmpty()) {
            Map<String, Object> weakest = heat.get(heat.size() - 1);
            alerts.add("关注区域「" + weakest.get("region") + "」本月体量偏低，建议复盘。");
        }
        Object erp = ((Map<?, ?>) crossSystemDataService.snapshot().get("erp"));
        if (erp instanceof Map<?, ?> em) {
            alerts.add("ERP 超期应收 " + em.get("overdueAmount") + " 元 / " + em.get("overdueBills") + " 笔。");
        }
        alerts.add("CRM 在途管道活跃，赢单率关注商务谈判阶段。");
        m.put("alerts", alerts);
        return m;
    }

    @GetMapping("/mobile/summary")
    public Map<String, Object> mobileSummary(@RequestParam(defaultValue = "E0001") String empNo) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("employee", digitalEmployeeService.get());
        m.put("favorites", personalDashboardService.listFavorites(empNo));
        m.put("heatmap", officeRepository.regionHeatmap(2026, 7));
        m.put("tasks", officeRepository.listOfficeTasks(empNo, "OPEN", 8));
        m.put("approvals", officeRepository.listApprovals("PENDING", 8));
        return m;
    }
}
