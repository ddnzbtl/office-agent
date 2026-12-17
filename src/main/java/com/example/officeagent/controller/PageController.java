package com.example.officeagent.controller;

import com.example.officeagent.service.DashboardService;
import com.example.officeagent.service.KnowledgeAdminService;
import com.example.officeagent.service.OrgAdminService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class PageController {

    private final DashboardService dashboardService;
    private final KnowledgeAdminService knowledgeAdminService;
    private final OrgAdminService orgAdminService;

    public PageController(DashboardService dashboardService,
                          KnowledgeAdminService knowledgeAdminService,
                          OrgAdminService orgAdminService) {
        this.dashboardService = dashboardService;
        this.knowledgeAdminService = knowledgeAdminService;
        this.orgAdminService = orgAdminService;
    }

    @GetMapping("/")
    public String index(Model model) {
        model.addAttribute("stats", dashboardService.stats());
        model.addAttribute("navActive", "home");
        return "index";
    }

    @GetMapping("/login")
    public String login() {
        return "login";
    }

    @GetMapping("/chat")
    public String chat(Model model) {
        model.addAttribute("navActive", "chat");
        return "chat";
    }

    @GetMapping("/admin")
    public String admin(Model model) {
        model.addAttribute("navActive", "admin");
        model.addAttribute("stats", dashboardService.stats());
        model.addAttribute("messages", dashboardService.recentMessages(30));
        model.addAttribute("sessions", dashboardService.recentSessions(20));
        model.addAttribute("steps", dashboardService.recentSteps(30));
        model.addAttribute("tasks", dashboardService.recentTasks(20));
        model.addAttribute("approvals", dashboardService.recentApprovals(20));
        model.addAttribute("reports", dashboardService.recentReports(15));
        model.addAttribute("artifacts", dashboardService.recentArtifacts(20));
        model.addAttribute("knowledgeDocs", knowledgeAdminService.listDocs());
        return "admin";
    }

    @GetMapping("/admin/eval")
    public String adminEval(Model model) {
        model.addAttribute("navActive", "eval");
        return "admin-eval";
    }

    @GetMapping("/admin/org")
    public String adminOrg(Model model) {
        model.addAttribute("navActive", "org");
        model.addAttribute("employees", orgAdminService.listEmployees(true));
        model.addAttribute("depts", orgAdminService.listDepts());
        return "admin-org";
    }

    @GetMapping("/admin/depts")
    public String adminDepts(Model model) {
        model.addAttribute("navActive", "depts");
        model.addAttribute("depts", orgAdminService.listDepts());
        return "admin-depts";
    }

    @GetMapping("/command-center")
    public String commandCenter(Model model) {
        model.addAttribute("navActive", "command");
        return "command-center";
    }

    @GetMapping("/whatif")
    public String whatif(Model model) {
        model.addAttribute("navActive", "whatif");
        return "whatif";
    }

    @GetMapping("/flow-editor")
    public String flowEditor(Model model) {
        model.addAttribute("navActive", "flow");
        return "flow-editor";
    }

    @GetMapping("/audit-replay")
    public String auditReplay(Model model) {
        model.addAttribute("navActive", "audit-replay");
        return "audit-replay";
    }

    @GetMapping("/playbook")
    public String playbook(Model model) {
        model.addAttribute("navActive", "playbook");
        return "playbook";
    }

    @GetMapping("/plugins")
    public String plugins(Model model) {
        model.addAttribute("navActive", "plugins");
        return "plugins";
    }

    /** 第四章课前：SSE / SseEmitter 专项实验页（不掺大模型）。 */
    @GetMapping("/learn/sse")
    public String learnSse(Model model) {
        model.addAttribute("navActive", "learn-sse");
        return "learn-sse";
    }

    @GetMapping("/m")
    public String mobile(Model model) {
        model.addAttribute("navActive", "mobile");
        return "mobile";
    }
}
