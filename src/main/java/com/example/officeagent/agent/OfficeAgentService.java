package com.example.officeagent.agent;

import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.config.TraceIdFilter;
import com.example.officeagent.domain.AgentResponse;
import com.example.officeagent.domain.InlineCard;
import com.example.officeagent.domain.SessionWorkspace;
import com.example.officeagent.domain.StepLog;
import com.example.officeagent.domain.TaskPlan;
import com.example.officeagent.domain.ThinkingPhase;
import com.example.officeagent.service.AgentAuditService;
import com.example.officeagent.service.AgentMetrics;
import com.example.officeagent.service.DigitalEmployeeService;
import com.example.officeagent.service.ExpertRouterService;
import com.example.officeagent.service.FaqEvolutionService;
import com.example.officeagent.service.PluginRegistryService;
import com.example.officeagent.service.SessionWorkspaceService;
import com.example.officeagent.service.TaskPlanService;
import com.example.officeagent.tool.ApprovalTool;
import com.example.officeagent.tool.ArtifactTool;
import com.example.officeagent.tool.ContactDirectoryTool;
import com.example.officeagent.tool.DemoTimeTool;
import com.example.officeagent.tool.VisionTool;
import com.example.officeagent.tool.ContentFactoryTool;
import com.example.officeagent.tool.DataIntelTool;
import com.example.officeagent.tool.FeishuCalendarTool;
import com.example.officeagent.tool.FeishuMessageTool;
import com.example.officeagent.tool.GovernanceTool;
import com.example.officeagent.tool.KnowledgeTool;
import com.example.officeagent.tool.MailTool;
import com.example.officeagent.tool.OfficeTaskTool;
import com.example.officeagent.tool.OrgLearningTool;
import com.example.officeagent.tool.ReportTool;
import com.example.officeagent.tool.SalesQueryTool;
import com.example.officeagent.tool.WorkspaceTool;
import org.slf4j.MDC;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Collectors;

/**
 * Agent 调度层核心（对应课件第四章：推理规划模块）。  编排
 *
 * <h3>本项目如何落地 ReAct</h3>
 * <ul>
 *   <li><b>Thought / Action / Observation</b>：由 Spring AI Tool Calling 在 {@link ChatClient#prompt()} 内自动多轮完成
 *       （模型决定调哪个 Tool、读回 Observation、再 Thought）</li>
 *   <li><b>显式计划卡（Plan-and-Execute 味道）</b>：调用前用 {@link TaskPlanService#plan} 启发式拆步，
 *       注入 Prompt 并经 {@link StreamProgress#plan} 推到前端，让「准备干什么」可见</li>
 *   <li><b>步数可观测</b>：各 Tool 经 {@link StepLogContext#run} 记轨迹；接近
 *       {@link OfficeAgentProperties#getMaxToolSteps()} 时提示用户拆轮</li>
 *   <li><b>结果整合</b>：模型最终 Final Answer 面向人说话；本类再挂上 steps / plan / thinking / 附件等结构化字段</li>
 * </ul>
 *
 * <p>典型 SSE 时序：{@code status(planning) → plan → status(acting) → step* → status(answering) → token* → result}
 */
@Service
public class OfficeAgentService {

    private final ChatClient chatClient;
    private final OfficeAgentProperties properties;
    private final AgentAuditService agentAuditService;
    private final AgentMetrics agentMetrics;
    private final SessionWorkspaceService workspaceService;
    private final ExpertRouterService expertRouterService;
    private final FaqEvolutionService faqEvolutionService;
    private final DigitalEmployeeService digitalEmployeeService;
    private final PluginRegistryService pluginRegistryService;
    /** 第四章重点：显式任务规划器，生成可读计划卡 */
    private final TaskPlanService taskPlanService;

    /**
     * 系统提示 = 「软性剧本」：约束何时必须调 Tool、如何整合数字与发送确认。
     * 与硬编码工作流引擎不同——具体 Action 仍由模型在 ReAct 循环里决策。
     */
    private static final String SYSTEM_PROMPT = """
            你是公司内部的智能办公数字员工（名片见会话注入），同时具备类 ChatGPT 的通用多模态对话能力。

            可用能力：
            - 通用看图与追问（askAboutImage）：用户上传普通图片后会附带视觉识别结果；追问画面细节时必须带 artifactNo 调用本工具，勿编造画面
            - 文生图（generateAiImage）：用户说「画一张…」「生成一张…图片」时调用，并展示下载链接
            - 按描述生成 PPT（generatePptFromDescription）：用户用自然语言要做培训/方案/介绍等通用演示文稿时优先调用；已有 slidesJson 可用 generateOutlinePptx
            - 知识库制度问答（knowledgeSearch）
            - 销售取数与分析（querySalesData / querySalesTrend / queryTopProducts；受权限沙箱约束）
            - 数据智能（runAnomalyRadar、whatIfSimulate、generateTempBoard、queryCrossSystem、explainMetric）
            - 流程治理（listApprovalFlows / advanceApprovalFlow / replayAudit / scanCompliance / checkGuardrail / explainDataScope）
            - 学习型组织（diffPolicy、onboardingDayPlan、FAQ、routeExpert、listPlugins、digitalEmployeeCard、getScenarioPlaybook）
            - 通讯录 / 日程 / 飞书 / 邮件（sendEmail 需 confirm；群发/敏感需 dualConfirm；外发自动脱敏）
            - 销售汇报 PPT（generateSalesPptx）/ 材料工厂 / 工作区 / 待办 / 审批草稿

            硬性规则：
            1. 业务数字必须来自销售或跨系统工具，严禁编造。问「毛利率怎么算」必须先 explainMetric。
            2. 制度问题必须先 knowledgeSearch，检索为空时明确说明，并引用 [n] 来源。
            3. 写操作 confirm=true；护栏拦截时按提示 dualConfirm。
            4. 组合任务优先工具链路；PPT/图片产物必须给出下载链接。
            5. 当前演示数据基准月 2026-07；「本月」按 2026-07。
            6. 用户问异常/预警时主动 runAnomalyRadar；经营会准备可用 getScenarioPlaybook。
            7. 遵循会话中的【专家路由】人格与工具子集提示。
            8. 普通闲聊、看图、生图、通用 PPT 属于基础能力：不要强行关联销售数据；上传图与销售无关时做自然多轮互动与追问。
            """;

    /**
     * 组装 ChatClient：系统提示 + 会话记忆 + 全量 Tool 注册。
     * <p>Tool 一旦进入 {@code defaultTools}，框架才可能在 ReAct 循环中 Action 到它（第四章故障表：新 Tool 调不到先查这里）。
     */
    public OfficeAgentService(ChatModel chatModel,
                              ChatMemory chatMemory,
                              KnowledgeTool knowledgeTool,
                              SalesQueryTool salesQueryTool,
                              ContactDirectoryTool contactDirectoryTool,
                              FeishuCalendarTool feishuCalendarTool,
                              FeishuMessageTool feishuMessageTool,
                              MailTool mailTool,
                              ReportTool reportTool,
                              OfficeTaskTool officeTaskTool,
                              ApprovalTool approvalTool,
                              ArtifactTool artifactTool,
                              VisionTool visionTool,
                              ContentFactoryTool contentFactoryTool,
                              WorkspaceTool workspaceTool,
                              DataIntelTool dataIntelTool,
                              GovernanceTool governanceTool,
                              OrgLearningTool orgLearningTool,
                              DemoTimeTool demoTimeTool,
                              OfficeAgentProperties properties,
                              AgentAuditService agentAuditService,
                              AgentMetrics agentMetrics,
                              SessionWorkspaceService workspaceService,
                              ExpertRouterService expertRouterService,
                              FaqEvolutionService faqEvolutionService,
                              DigitalEmployeeService digitalEmployeeService,
                              PluginRegistryService pluginRegistryService,
                              TaskPlanService taskPlanService) {
        this.properties = properties;
        this.agentAuditService = agentAuditService;
        this.agentMetrics = agentMetrics;
        this.workspaceService = workspaceService;
        this.expertRouterService = expertRouterService;
        this.faqEvolutionService = faqEvolutionService;
        this.digitalEmployeeService = digitalEmployeeService;
        this.pluginRegistryService = pluginRegistryService;
        this.taskPlanService = taskPlanService;
        this.chatClient = ChatClient.builder(chatModel)
                .defaultSystem(SYSTEM_PROMPT)
                // 按 sessionId 记住多轮对话，王牌组合任务可分多轮继续
                .defaultAdvisors(MessageChatMemoryAdvisor.builder(chatMemory).build())
                //将工具注册进来  已便使用 
                .defaultTools(knowledgeTool, salesQueryTool, contactDirectoryTool,
                        feishuCalendarTool, feishuMessageTool, mailTool,
                        reportTool, officeTaskTool, approvalTool, artifactTool, visionTool,
                        contentFactoryTool, workspaceTool,demoTimeTool,
                        dataIntelTool, governanceTool, orgLearningTool)
                .build();
    }

    /** 同步对话：一整轮规划 → 工具调用 → 整合答复后一次性返回。 */
    public AgentResponse chat(String sessionId, String userMessage, String userEmpNo) {
        return chatInternal(sessionId, userMessage, userEmpNo, null);
    }

    /** 流式对话（仅 token）：适合只要打字机效果、不关心计划卡的调用方。 */
    public AgentResponse chatStream(String sessionId, String userMessage, String userEmpNo,
                                    Consumer<String> onToken) {
        return chatInternal(sessionId, userMessage, userEmpNo, StreamProgress.of(onToken));
    }

    /**
     * 流式对话（完整进度）：推送 plan / step / status / token，对应前端「执行计划卡 + 步骤时间线」。
     */
    public AgentResponse chatStream(String sessionId, String userMessage, String userEmpNo,
                                    StreamProgress progress) {
        return chatInternal(sessionId, userMessage, userEmpNo, progress);
    }

    /**
     * 单轮 Agent 编排主流程（第四章核心代码路径）。
     *
     * <ol>
     *   <li>初始化 ThreadLocal：步骤日志、副作用、请求上下文</li>
     *   <li><b>拆解</b>：{@code TaskPlanService.plan} → SSE {@code plan} → 注入【本轮计划】</li>
     *   <li><b>执行</b>：ChatClient 触发框架内 ReAct（Thought→Action→Observation 多轮）</li>
     *   <li><b>整合</b>：收集 StepLog / 思考链 / 附件 / 待确认写操作，组装 {@link AgentResponse}</li>
     *   <li>审计落库；finally 清理 ThreadLocal，防止线程池复用泄漏</li>
     * </ol>
     */
    private AgentResponse chatInternal(String sessionId, String userMessage, String userEmpNo,
                                       StreamProgress progress) {
        if (!StringUtils.hasText(userMessage)) {
            return AgentResponse.of("-", sessionId, "请输入有效指令。", List.of());
        }
        if (userMessage.length() > 8000) {
            return AgentResponse.of("-", sessionId, "单次指令过长（上限 8000 字），请精简后重试。", List.of());
        }

        String sid = StringUtils.hasText(sessionId) ? sessionId.trim() : "session-" + UUID.randomUUID();
        String requestId = "req-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String emp = StringUtils.hasText(userEmpNo) ? userEmpNo : "E0001";
        String traceId = MDC.get(TraceIdFilter.TRACE_ID);

        // —— 本轮上下文：工具轨迹 / 前端卡片副作用 / session·request·工号 ——
        StepLogContext.start();
        RoundSideEffects.start();
        RequestContext.set(sid, requestId, emp);
        long started = System.currentTimeMillis();
        boolean success = true;
        TaskPlan plan = null;
        try {
            // 流式：先告诉前端进入「规划」阶段，并把 step 监听器挂上（Tool 一跑完就推 SSE）
            if (progress != null) {
                progress.status(Map.of("phase", "planning", "requestId", requestId));
                StepLogContext.setListener(progress::step);
            }

            SessionWorkspace workspace = workspaceService.get(sid);
            maybeAutoBindWorkspace(userMessage, workspace, sid);
            workspace = workspaceService.get(sid);
            faqEvolutionService.observe(userMessage);

            // ========== 4.2 任务拆解：显式计划卡 ==========
            // 关键词启发式生成可读步骤（不是死板工作流引擎；真正选 Tool 仍由模型完成）
            plan = taskPlanService.plan(userMessage);
            if (progress != null) {
                progress.plan(plan); // SSE event: plan → 前端立刻渲染计划卡
                progress.status(Map.of("phase", "acting", "strategy", plan.getStrategy()));
            }
            String planDetail = plan.getSteps().stream().collect(Collectors.joining(" → "));
            RoundSideEffects.addThinking(new ThinkingPhase("PLAN", "规划",
                    plan.getStrategy() + "：" + planDetail, "done"));

            // 把计划写进本轮 User Prompt，引导模型按步选工具（软约束，非强制状态机）
            StringBuilder prefix = new StringBuilder();
            prefix.append(digitalEmployeeService.cardText()).append("\n");
            prefix.append(expertRouterService.promptBlock(userMessage)).append("\n");
            prefix.append("【本轮计划】\n");
            for (int i = 0; i < plan.getSteps().size(); i++) {
                prefix.append(i + 1).append(". ").append(plan.getSteps().get(i)).append("\n");
            }
            if (!pluginRegistryService.isEnabled("mail")) {
                prefix.append("【插件】mail 已关闭，勿调用 sendEmail。\n");
            }
            if (!pluginRegistryService.isEnabled("image")) {
                prefix.append("【插件】image 已关闭，勿调用 generateAiImage。\n");
            }
            if (!pluginRegistryService.isEnabled("knowledge")) {
                prefix.append("【插件】knowledge 已关闭，勿调用 knowledgeSearch。\n");
            }
            String wsBlock = workspace.toPromptBlock();
            if (StringUtils.hasText(wsBlock)) {
                prefix.append(wsBlock).append("\n");
            }
            String promptUser = prefix + "\n用户指令：" + userMessage;

            // ========== 4.1 ReAct 执行：框架内自动多轮 Tool Calling ==========
            // Thought→Action→Observation 循环发生在 call() 内部；业务层看到的是最终 content + StepLog
            String answer = chatClient.prompt()
                    .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, sid))
                    .user(promptUser)
                    .call()
                    .content();

            // ========== 4.2 结果整合：面向人的答复 + 结构化元数据 ==========
            if (progress != null) {
                progress.status(Map.of("phase", "answering"));
                // 完整版在拿到最终答案后再切块推 token（演示打字机；真实 token 流可改为流式 ChatClient）
                emitChunks(answer, progress::token);
            }

            List<StepLog> steps = StepLogContext.getAndClear();
            for (StepLog step : steps) {
                agentMetrics.recordTool(step.getToolName());
            }
            // 根据真实工具轨迹补全「选工具 / 校验 / 确认」思考链节点
            appendThinkingFromSteps(steps);

            // 多步复杂任务防护：步数触顶则提示拆轮（对应课件 4.3 故障对策）
            boolean truncated = steps.size() >= properties.getMaxToolSteps();
            if (truncated) {
                answer = answer + "\n\n（提示：本轮工具调用步数已接近上限 "
                        + properties.getMaxToolSteps() + "，复杂任务可拆成多轮。）";
            }

            // 把待确认写操作、产物附件折叠成前端内联卡片
            List<InlineCard> cards = new ArrayList<>(RoundSideEffects.getCards());
            RoundSideEffects.getPending().forEach(p -> cards.add(InlineCard.confirm(p)));
            RoundSideEffects.getAttachments().forEach(a -> cards.add(InlineCard.artifact(a)));

            agentAuditService.recordRound(sid, requestId, emp, userMessage, answer, steps);
            AgentResponse response = new AgentResponse(requestId, sid, answer, steps, truncated);
            response.setTraceId(traceId);
            response.setPendingWrites(RoundSideEffects.getPending());
            response.setCitations(RoundSideEffects.getCitations());
            response.setAttachments(RoundSideEffects.getAttachments());
            response.setCards(cards);
            response.setThinking(RoundSideEffects.getThinking());
            response.setWorkspace(workspaceService.get(sid));
            response.setPlan(plan); // 同步接口也能拿到计划卡，评测/回放可用
            agentMetrics.recordChat(System.currentTimeMillis() - started, true, steps.size());
            return response;
        } catch (Exception e) {
            success = false;
            List<StepLog> steps = StepLogContext.getAndClear();
            appendThinkingFromSteps(steps);
            RoundSideEffects.addThinking(new ThinkingPhase("ERROR", "异常", friendlyError(e), "error"));
            String answer = friendlyError(e);
            agentAuditService.recordRound(sid, requestId, emp, userMessage, answer, steps);
            AgentResponse response = new AgentResponse(requestId, sid, answer, steps, false);
            response.setTraceId(traceId);
            response.setPendingWrites(RoundSideEffects.getPending());
            response.setCitations(RoundSideEffects.getCitations());
            response.setAttachments(RoundSideEffects.getAttachments());
            response.setCards(RoundSideEffects.getCards());
            response.setThinking(RoundSideEffects.getThinking());
            response.setWorkspace(workspaceService.get(sid));
            response.setPlan(plan);
            agentMetrics.recordChat(System.currentTimeMillis() - started, false, steps.size());
            return response;
        } finally {
            // 线程池复用场景必须清理，否则下一请求会串会话/串步骤
            RequestContext.clear();
            RoundSideEffects.clear();
        }
    }

    /**
     * 根据用户消息关键词自动绑定会话工作区焦点（多轮复杂任务的「主题记忆」辅助）。
     */
    private void maybeAutoBindWorkspace(String userMessage, SessionWorkspace workspace, String sid) {
        if (workspace.hasFocus() || !StringUtils.hasText(userMessage)) {
            return;
        }
        String msg = userMessage.trim();
        if (msg.contains("固定") || msg.contains("工作区") || msg.contains("围绕")) {
            String topic = null;
            String month = null;
            String region = null;
            String customer = null;
            if (msg.contains("本月销售") || msg.contains("销售")) {
                topic = "本月销售";
                month = "2026-07";
            }
            if (msg.contains("华东")) region = "华东";
            else if (msg.contains("华北")) region = "华北";
            else if (msg.contains("华南")) region = "华南";
            if (msg.contains("客户")) {
                topic = topic == null ? "客户跟进" : topic;
                customer = extractCustomerHint(msg);
            }
            if (topic != null || month != null || region != null || customer != null) {
                workspaceService.update(sid, topic, month, region, customer, null);
            }
        }
    }

    private static String extractCustomerHint(String msg) {
        int i = msg.indexOf("客户");
        if (i < 0) return null;
        String rest = msg.substring(i + 2).replaceAll("[，。！？\\s].*$", "").trim();
        if (rest.length() >= 2 && rest.length() <= 20) {
            return rest;
        }
        return null;
    }

    /**
     * 用真实 StepLog 反推思考链可视化节点（规划已在前面写入 PLAN）。
     * <p>对应前端「Agent 思考」轨道：选工具 → 校验 Observation → 是否需用户确认。
     */
    private void appendThinkingFromSteps(List<StepLog> steps) {
        if (steps == null || steps.isEmpty()) {
            RoundSideEffects.addThinking(new ThinkingPhase("TOOL", "选工具", "本轮未调用工具，直接答复", "done"));
            RoundSideEffects.addThinking(new ThinkingPhase("VERIFY", "校验", "无外部数据依赖", "done"));
            RoundSideEffects.addThinking(new ThinkingPhase("CONFIRM", "确认", "完成回复", "done"));
            return;
        }
        Set<String> names = steps.stream()
                .map(StepLog::getToolName)
                .filter(StringUtils::hasText)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        RoundSideEffects.addThinking(new ThinkingPhase("TOOL", "选工具",
                "调用：" + String.join(" → ", names), "done"));
        long fails = steps.stream().filter(s -> !s.isSuccess()).count();
        RoundSideEffects.addThinking(new ThinkingPhase("VERIFY", "校验",
                fails == 0 ? "工具结果校验通过" : ("有 " + fails + " 步失败，已反馈用户"),
                fails == 0 ? "done" : "warn"));
        boolean needConfirm = !RoundSideEffects.getPending().isEmpty();
        RoundSideEffects.addThinking(new ThinkingPhase("CONFIRM", "确认",
                needConfirm ? "存在待确认写操作，请用户点选确认" : "无需额外确认",
                needConfirm ? "pending" : "done"));
    }

    /** 将超时 / Key 无效等底层异常翻译成可操作的中文提示（多步任务中途失败时的用户体验）。 */
    private String friendlyError(Exception e) {
        String raw = e.getMessage() == null ? "" : e.getMessage();
        String lower = raw.toLowerCase();
        Throwable root = e;
        while (root.getCause() != null) {
            root = root.getCause();
        }
        String rootMsg = root.getMessage() == null ? root.getClass().getSimpleName() : root.getMessage();

        if (lower.contains("timed out") || lower.contains("timeout")
                || rootMsg.toLowerCase().contains("timed out")
                || root instanceof java.util.concurrent.TimeoutException) {
            return """
                    调用通义千问超时（网络或服务响应过慢）。

                    请检查：
                    1. 本机能否访问 https://dashscope.aliyuncs.com （浏览器或 curl）
                    2. AI_DASHSCOPE_API_KEY / spring.ai.dashscope.api-key 是否有效
                    3. 是否需要代理；若公司网络拦截外网，需配置可用代理
                    4. 已将读超时调至约 180 秒，可稍后再试一次较短指令

                    技术信息：""" + rootMsg;
        }
        if (lower.contains("401") || lower.contains("invalid") && lower.contains("api")
                || lower.contains("unauthorized")) {
            return "通义 API Key 无效或未配置，请检查 spring.ai.dashscope.api-key / 环境变量 AI_DASHSCOPE_API_KEY。";
        }
        return "Agent 执行失败：" + rootMsg
                + "。若已完成部分取数，可在管理后台查看审计后重试。traceId="
                + MDC.get(TraceIdFilter.TRACE_ID);
    }

    /**
     * 将完整答复切块推送，模拟 token 流（演示用）。
     * <p>真实生产可改为 ChatClient 真正的流式 API，边生成边推。
     */
    private void emitChunks(String answer, Consumer<String> onToken) {
        if (!StringUtils.hasText(answer) || onToken == null) {
            return;
        }
        int size = 12;
        for (int i = 0; i < answer.length(); i += size) {
            onToken.accept(answer.substring(i, Math.min(i + size, answer.length())));
        }
    }
}
