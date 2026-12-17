package com.example.officeagent.service;

import com.example.officeagent.agent.OfficeAgentService;
import com.example.officeagent.domain.AgentResponse;
import com.example.officeagent.domain.StepLog;
import com.example.officeagent.domain.TaskPlan;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 50 条办公指令评测：plan 模式快速出完成率；full 模式跑真实 Agent。
 */
@Service
public class EvalSuiteService {

    private final ObjectMapper objectMapper;
    private final TaskPlanService taskPlanService;
    private final OfficeAgentService officeAgentService;
    private volatile List<EvalCase> cache;

    public EvalSuiteService(ObjectMapper objectMapper,
                            TaskPlanService taskPlanService,
                            OfficeAgentService officeAgentService) {
        this.objectMapper = objectMapper;
        this.taskPlanService = taskPlanService;
        this.officeAgentService = officeAgentService;
    }

    public List<EvalCase> loadCases() {
        if (cache != null) return cache;
        synchronized (this) {
            if (cache != null) return cache;
            try (InputStream in = new ClassPathResource("eval/office-eval-50.json").getInputStream()) {
                cache = objectMapper.readValue(in, new TypeReference<>() {});
            } catch (Exception e) {
                throw new IllegalStateException("无法加载评测集 eval/office-eval-50.json: " + e.getMessage(), e);
            }
            return cache;
        }
    }

    /**
     * @param mode plan | full
     * @param limit 跑前 N 条，0=全部
     */
    public Map<String, Object> run(String mode, int limit, String userEmpNo) {
        String m = StringUtils.hasText(mode) ? mode.trim().toLowerCase() : "plan";
        List<EvalCase> all = loadCases();
        int n = limit <= 0 ? all.size() : Math.min(limit, all.size());
        List<EvalCase> cases = all.subList(0, n);

        List<Map<String, Object>> rows = new ArrayList<>();
        int passed = 0;
        long started = System.currentTimeMillis();

        for (EvalCase c : cases) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("id", c.id());
            row.put("category", c.category());
            row.put("instruction", c.instruction());
            row.put("expectTools", c.expectTools());

            boolean ok;
            List<String> actual;
            String detail;
            if ("full".equals(m)) {
                String sid = "eval-" + c.id() + "-" + UUID.randomUUID().toString().substring(0, 8);
                AgentResponse resp = officeAgentService.chat(sid, c.instruction(), userEmpNo);
                actual = resp.getSteps() == null ? List.of() :
                        resp.getSteps().stream().map(StepLog::getToolName).distinct().toList();
                ok = matchTools(c.expectTools(), actual, c.requireAll());
                detail = truncate(resp.getAnswer(), 160);
                row.put("requestId", resp.getRequestId());
            } else {
                TaskPlan plan = taskPlanService.plan(c.instruction());
                actual = taskPlanService.expectedTools(plan);
                ok = matchTools(c.expectTools(), actual, c.requireAll());
                detail = String.join(" → ", plan.getSteps());
                row.put("strategy", plan.getStrategy());
            }
            row.put("actualTools", actual);
            row.put("pass", ok);
            row.put("detail", detail);
            if (ok) passed++;
            rows.add(row);
        }

        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("mode", m);
        summary.put("total", n);
        summary.put("passed", passed);
        summary.put("failed", n - passed);
        summary.put("completionRate", n == 0 ? 0.0 : Math.round(passed * 1000.0 / n) / 10.0);
        summary.put("elapsedMs", System.currentTimeMillis() - started);
        summary.put("datasetSize", all.size());
        summary.put("userEmpNo", userEmpNo);

        Map<String, Object> byCat = new LinkedHashMap<>();
        Map<String, int[]> cat = new LinkedHashMap<>();
        for (Map<String, Object> r : rows) {
            String k = String.valueOf(r.get("category"));
            cat.computeIfAbsent(k, x -> new int[2]);
            cat.get(k)[0]++;
            if (Boolean.TRUE.equals(r.get("pass"))) cat.get(k)[1]++;
        }
        cat.forEach((k, v) -> byCat.put(k, Map.of(
                "total", v[0],
                "passed", v[1],
                "rate", v[0] == 0 ? 0.0 : Math.round(v[1] * 1000.0 / v[0]) / 10.0
        )));
        summary.put("byCategory", byCat);

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("summary", summary);
        out.put("cases", rows);
        return out;
    }

    private static boolean matchTools(List<String> expect, List<String> actual, boolean requireAll) {
        if (expect == null || expect.isEmpty()) {
            return true;
        }
        Set<String> act = actual == null ? Set.of() :
                actual.stream().map(String::toLowerCase).collect(Collectors.toCollection(LinkedHashSet::new));
        List<String> exp = expect.stream().filter(StringUtils::hasText).map(String::toLowerCase).toList();
        if (exp.isEmpty()) return true;
        long hit = exp.stream().filter(act::contains).count();
        if (requireAll) {
            return hit == exp.size();
        }
        // 默认：至少命中 1 个关键期望工具（或半数以上）
        return hit >= Math.max(1, (exp.size() + 1) / 2);
    }

    private static String truncate(String s, int n) {
        if (s == null) return "";
        return s.length() <= n ? s : s.substring(0, n) + "…";
    }

    public record EvalCase(String id, String category, String instruction,
                           List<String> expectTools, boolean requireAll) {
        public EvalCase {
            if (expectTools == null) expectTools = List.of();
        }
    }
}
