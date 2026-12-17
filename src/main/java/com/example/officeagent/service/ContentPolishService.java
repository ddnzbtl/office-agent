package com.example.officeagent.service;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 长文润色 / 口径转换。
 */
@Service
public class ContentPolishService {

    private final ChatModel chatModel;

    public ContentPolishService(ChatModel chatModel) {
        this.chatModel = chatModel;
    }

    /**
     * 按指定风格对原始文本进行 AI 润色或口径转换。
     * <p>核心流程：
     * <ol>
     *   <li>校验 rawText 非空，解析 style（EXEC_REPORT / CUSTOMER / BILINGUAL）</li>
     *   <li>选择对应润色指令，拼接原文构造 Prompt</li>
     *   <li>调用 ChatModel 生成结果并包装为「润色结果 · 风格」文本</li>
     * </ol>
     *
     * @param style EXEC_REPORT=对上汇报口径 / CUSTOMER=对客户话术 / BILINGUAL=中英对照
     */
    public String polish(String rawText, String style) {
        if (!StringUtils.hasText(rawText)) {
            return "待润色文本不能为空。";
        }
        String mode = StringUtils.hasText(style) ? style.trim().toUpperCase() : "EXEC_REPORT";
        String instruction = switch (mode) {
            case "CUSTOMER" -> "请把下面口语化内容改写成专业、礼貌的「对客户话术」，保留事实，去掉内部黑话，输出中文。";
            case "BILINGUAL" -> "请把下面内容改写成正式中文，并给出对应英文（中英对照分段）。";
            default -> "请把下面口语/会议纪要改写成适合「对上级汇报」的正式书面口径：结构清晰、结论先行、少口语，输出中文。";
        };
        String prompt = instruction + "\n\n原文：\n" + rawText.trim();
        try {
            String out = chatModel.call(new Prompt(prompt)).getResult().getOutput().getText();
            return "【润色结果 · " + mode + "】\n" + (out == null ? "" : out.trim());
        } catch (Exception e) {
            return "润色失败：" + e.getMessage();
        }
    }
}
