package com.example.officeagent.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.InputStream;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertTrue;

class EvalPlanSmokeTest {

    @Test
    void planModeCompletionRateShouldBeHigh() throws Exception {
        TaskPlanService planner = new TaskPlanService();
        ObjectMapper mapper = new ObjectMapper();
        List<EvalSuiteService.EvalCase> cases;
        try (InputStream in = getClass().getResourceAsStream("/eval/office-eval-50.json")) {
            cases = mapper.readValue(in, new TypeReference<>() {});
        }
        int passed = 0;
        StringBuilder fails = new StringBuilder();
        for (EvalSuiteService.EvalCase c : cases) {
            var plan = planner.plan(c.instruction());
            var actual = planner.expectedTools(plan);
            boolean ok = match(c.expectTools(), actual, c.requireAll());
            if (ok) passed++;
            else fails.append(c.id()).append(" expect=").append(c.expectTools())
                    .append(" actual=").append(actual).append('\n');
        }
        double rate = passed * 100.0 / cases.size();
        System.out.println("plan completionRate=" + rate + "% passed=" + passed + "/" + cases.size());
        if (fails.length() > 0) System.out.println(fails);
        assertTrue(rate >= 90.0, "plan 完成率应≥90%，实际=" + rate + "\n" + fails);
    }

    private static boolean match(List<String> expect, List<String> actual, boolean requireAll) {
        if (expect == null || expect.isEmpty()) return true;
        var act = actual.stream().map(String::toLowerCase).toList();
        long hit = expect.stream().filter(e -> act.contains(e.toLowerCase())).count();
        if (requireAll) return hit == expect.size();
        return hit >= Math.max(1, (expect.size() + 1) / 2);
    }
}
