package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.service.DigitalEmployeeService;
import com.example.officeagent.service.ExpertRouterService;
import com.example.officeagent.service.FaqEvolutionService;
import com.example.officeagent.service.OnboardingCoachService;
import com.example.officeagent.service.PluginRegistryService;
import com.example.officeagent.service.PolicyDiffService;
import com.example.officeagent.service.ScenarioPlaybookService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class OrgLearningTool {

    private final PolicyDiffService policyDiffService;
    private final OnboardingCoachService onboardingCoachService;
    private final FaqEvolutionService faqEvolutionService;
    private final ExpertRouterService expertRouterService;
    private final PluginRegistryService pluginRegistryService;
    private final DigitalEmployeeService digitalEmployeeService;
    private final ScenarioPlaybookService scenarioPlaybookService;

    public OrgLearningTool(PolicyDiffService policyDiffService,
                           OnboardingCoachService onboardingCoachService,
                           FaqEvolutionService faqEvolutionService,
                           ExpertRouterService expertRouterService,
                           PluginRegistryService pluginRegistryService,
                           DigitalEmployeeService digitalEmployeeService,
                           ScenarioPlaybookService scenarioPlaybookService) {
        this.policyDiffService = policyDiffService;
        this.onboardingCoachService = onboardingCoachService;
        this.faqEvolutionService = faqEvolutionService;
        this.expertRouterService = expertRouterService;
        this.pluginRegistryService = pluginRegistryService;
        this.digitalEmployeeService = digitalEmployeeService;
        this.scenarioPlaybookService = scenarioPlaybookService;
    }

    /**
     * 制度变更 diff：对比旧版与新版摘要差异。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 docKey</li>
     *   <li>委托 PolicyDiffService.diff 对比 oldContent 与 newContent（newContent 空则读 docKey 当前版）</li>
     *   <li>返回变更摘要文本</li>
     * </ol>
     */
    @Tool(description = "制度变更 diff：对比旧版与新版（或 docKey 当前内容），摘要改了什么。")
    public String diffPolicy(
            @ToolParam(description = "知识库 docKey，可空") String docKey,
            @ToolParam(description = "旧版正文") String oldContent,
            @ToolParam(description = "新版正文，空则读 docKey") String newContent) {
        return StepLogContext.run("diffPolicy", "doc=" + docKey,
                () -> policyDiffService.diff(docKey, oldContent, newContent));
    }

    /**
     * 新人 onboarding：按入职第 N 天推送任务与测验。
     * <p>核心流程：
     * <ol>
     *   <li>dayN 为空默认第 1 天，解析 createTasks 布尔值</li>
     *   <li>经 StepLogContext 记录 day 与 empNo</li>
     *   <li>委托 OnboardingCoachService.planForDay 生成任务清单，可选创建待办</li>
     * </ol>
     */
    @Tool(description = "新人 onboarding：按入职第 N 天推送任务与测验。")
    public String onboardingDayPlan(
            @ToolParam(description = "入职第几天，1-90") Integer dayN,
            @ToolParam(description = "新人工号") String empNo,
            @ToolParam(description = "是否创建待办 true/false") String createTasks) {
        int d = dayN == null ? 1 : dayN;
        boolean create = createTasks != null && ("true".equalsIgnoreCase(createTasks) || "1".equals(createTasks));
        return StepLogContext.run("onboardingDayPlan", "day=" + d,
                () -> onboardingCoachService.planForDay(d, empNo, create));
    }

    /**
     * 列出 FAQ 自进化候选（高频对话沉淀，待人工审核）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 包装执行</li>
     *   <li>委托 FaqEvolutionService.listCandidates 查询待审核候选</li>
     *   <li>返回候选 ID、问题与频次摘要</li>
     * </ol>
     */
    @Tool(description = "列出 FAQ 自进化候选（高频对话沉淀，待人工审核）。")
    public String listFaqCandidates() {
        return StepLogContext.run("listFaqCandidates", "-", faqEvolutionService::listCandidates);
    }

    /**
     * 审核 FAQ 候选并入库知识库。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 candidateId</li>
     *   <li>委托 FaqEvolutionService.approve 校验候选并写入标准答案 Markdown</li>
     *   <li>返回入库结果确认</li>
     * </ol>
     */
    @Tool(description = "审核 FAQ 候选并入库知识库。")
    public String approveFaqCandidate(
            @ToolParam(description = "候选 ID") String candidateId,
            @ToolParam(description = "标准答案 Markdown") String answerMd) {
        return StepLogContext.run("approveFaqCandidate", "id=" + candidateId,
                () -> faqEvolutionService.approve(candidateId, answerMd));
    }

    /**
     * 专家路由预览：按问题匹配财务/法务/IT/销售等人格与工具子集。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 包装执行</li>
     *   <li>委托 ExpertRouterService.describe 分析问题意图</li>
     *   <li>拼接 persona、expert 名称与优先工具列表返回</li>
     * </ol>
     */
    @Tool(description = "专家路由预览：财务/法务/IT/销售人格与工具子集。")
    public String routeExpert(
            @ToolParam(description = "用户问题") String question) {
        return StepLogContext.run("routeExpert", "-", () -> {
            var d = expertRouterService.describe(question);
            return "【专家路由】" + d.get("persona") + "（" + d.get("expert") + "）\n优先工具："
                    + d.get("tools");
        });
    }

    /**
     * 列出插件市场开关状态。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 包装执行</li>
     *   <li>委托 PluginRegistryService.listText 读取各插件 enabled 状态</li>
     *   <li>返回插件 key 与开关摘要</li>
     * </ol>
     */
    @Tool(description = "列出插件市场开关状态。")
    public String listPlugins() {
        return StepLogContext.run("listPlugins", "-", pluginRegistryService::listText);
    }

    /**
     * 开关指定插件（calendar/mail/knowledge 等）。
     * <p>核心流程：
     * <ol>
     *   <li>解析 enabled 为布尔值</li>
     *   <li>经 StepLogContext 记录 key 与开关状态</li>
     *   <li>委托 PluginRegistryService.setEnabled 更新并返回结果</li>
     * </ol>
     */
    @Tool(description = "开关插件：calendar/mail/knowledge/image/feishu/erp_mock/crm_mock。")
    public String setPluginEnabled(
            @ToolParam(description = "插件 key") String key,
            @ToolParam(description = "true/false") String enabled) {
        boolean on = enabled != null && ("true".equalsIgnoreCase(enabled) || "1".equals(enabled));
        return StepLogContext.run("setPluginEnabled", key + "=" + on, () -> {
            var r = pluginRegistryService.setEnabled(key, on);
            return r.toString();
        });
    }

    /**
     * 查看或更新数字员工名片。
     * <p>核心流程：
     * <ol>
     *   <li>若 name/title/avatar/motto/scope 任一非空，调用 DigitalEmployeeService.update</li>
     *   <li>经 StepLogContext 记录 name 参数</li>
     *   <li>调用 cardText 返回当前名片格式化文本</li>
     * </ol>
     */
    @Tool(description = "查看或更新数字员工名片。传 name 等非空则更新。")
    public String digitalEmployeeCard(
            @ToolParam(description = "姓名，可空") String name,
            @ToolParam(description = "职位，可空") String title,
            @ToolParam(description = "头像字母，可空") String avatar,
            @ToolParam(description = "座右铭，可空") String motto,
            @ToolParam(description = "职责，可空") String scope) {
        return StepLogContext.run("digitalEmployeeCard", "name=" + name, () -> {
            if (name != null || title != null || avatar != null || motto != null || scope != null) {
                digitalEmployeeService.update(name, title, avatar, motto, scope);
            }
            return digitalEmployeeService.cardText();
        });
    }

    /**
     * 获取「季度经营会准备」场景剧本（5 步演示）。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 包装执行</li>
     *   <li>委托 ScenarioPlaybookService.playbookText 加载预置剧本</li>
     *   <li>返回分步工具调用建议与演示说明</li>
     * </ol>
     */
    @Tool(description = "获取「季度经营会准备」场景剧本（5 步演示）。")
    public String getScenarioPlaybook() {
        return StepLogContext.run("getScenarioPlaybook", "-", scenarioPlaybookService::playbookText);
    }
}
