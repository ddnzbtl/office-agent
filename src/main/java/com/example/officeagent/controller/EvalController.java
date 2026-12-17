package com.example.officeagent.controller;

import com.example.officeagent.service.CurrentUserService;
import com.example.officeagent.service.EvalSuiteService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@RequestMapping("/api/admin/eval")
public class EvalController {

    private final EvalSuiteService evalSuiteService;
    private final CurrentUserService currentUserService;

    public EvalController(EvalSuiteService evalSuiteService, CurrentUserService currentUserService) {
        this.evalSuiteService = evalSuiteService;
        this.currentUserService = currentUserService;
    }

    @GetMapping("/cases")
    public Map<String, Object> cases() {
        var list = evalSuiteService.loadCases();
        return Map.of("total", list.size(), "cases", list);
    }

    /**
     * mode=plan 毫秒级规划对齐（答辩默认）；mode=full 真实跑 Agent（建议 limit≤5）。
     */
    @PostMapping("/run")
    public Map<String, Object> run(@RequestParam(defaultValue = "plan") String mode,
                                   @RequestParam(defaultValue = "0") int limit,
                                   @RequestParam(required = false) String userEmpNo) {
        String emp = currentUserService.resolveEmpNo(userEmpNo);
        return evalSuiteService.run(mode, limit, emp);
    }
}
