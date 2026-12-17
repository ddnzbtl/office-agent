package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.knowledge.KnowledgeSearchService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;

@Component
public class KnowledgeTool {

    private final KnowledgeSearchService knowledgeSearchService;

    public KnowledgeTool(KnowledgeSearchService knowledgeSearchService) {
        this.knowledgeSearchService = knowledgeSearchService;
    }

    /**
     * 从企业知识库检索制度/流程/FAQ 段落。
     * <p>核心流程：
     * <ol>
     *   <li>截取问题前 60 字作为日志预览</li>
     *   <li>经 StepLogContext 记录当前检索模式与问题摘要</li>
     *   <li>委托 KnowledgeSearchService.search 执行向量/关键词检索并返回摘要</li>
     *   System Prompt[全局系统提示] 和 Tool description【单个工具的说明书】
     * </ol>
     */
    @Tool(description = "从企业知识库检索制度、流程、FAQ。"
            + "适用于报销、请假、考勤、会议、VPN、入职、采购、绩效等问题。"
            + "输入用户问题，返回相关制度段落摘要，不要编造未检索到的内容。")
    public String knowledgeSearch(
            @ToolParam(description = "用户的自然语言问题，如「出差报销需要哪些票据」") String question) {
        String preview = question == null ? "" : (question.length() <= 60 ? question : question.substring(0, 60) + "...");
        return StepLogContext.run("knowledgeSearch",
                "mode=" + knowledgeSearchService.currentMode() + ", q=" + preview,
                () -> knowledgeSearchService.search(question));
    }
}
