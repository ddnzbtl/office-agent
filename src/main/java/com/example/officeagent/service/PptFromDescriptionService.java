package com.example.officeagent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

/**
 * 按自然语言描述生成通用大纲 PPT：先让 ChatModel 扩写成 slides JSON，再落盘 PPTX。
 */
@Service
public class PptFromDescriptionService {

    private static final Logger log = LoggerFactory.getLogger(PptFromDescriptionService.class);

    private final ChatModel chatModel;
    private final OutlinePptxService outlinePptxService;
    private final ObjectMapper objectMapper;

    public PptFromDescriptionService(ChatModel chatModel,
                                     OutlinePptxService outlinePptxService,
                                     ObjectMapper objectMapper) {
        this.chatModel = chatModel;
        this.outlinePptxService = outlinePptxService;
        this.objectMapper = objectMapper;
    }

    /**
     * 按自然语言描述生成 PPT：先让 ChatModel 扩写大纲 JSON，再渲染 PPTX。
     * <p>核心流程：
     * <ol>
     *   <li>校验 description，构造大纲生成 prompt 调用 ChatModel</li>
     *   <li>extractJson 清洗模型输出，解析 title 与 slides 数组</li>
     *   <li>委托 OutlinePptxService.generate 落盘 PPTX</li>
     * </ol>
     */
    public String generate(String description, String titleHint) {
        if (!StringUtils.hasText(description)) {
            return "PPT 描述不能为空。请用自然语言说明主题、受众与希望包含的要点。";
        }
        String desc = description.trim();
        if (desc.length() > 4000) {
            desc = desc.substring(0, 4000);
        }
        try {
            String outlinePrompt = """
                    你是演示文稿大纲助手。根据用户描述生成 PPT 大纲，只输出合法 JSON，不要 Markdown 代码块，不要解释。
                    JSON 格式：
                    {"title":"总标题","slides":[{"title":"页标题","bullets":["要点1","要点2","要点3"]}]}
                    要求：
                    - 5～10 页（内容页）
                    - 每页 3～5 条要点，简洁可上屏
                    - 中文
                    - 若提供了标题提示，优先采用
                    标题提示：%s
                    用户描述：
                    %s
                    """.formatted(
                    StringUtils.hasText(titleHint) ? titleHint.trim() : "（无，请自拟）",
                    desc);

            String raw = chatModel.call(new Prompt(outlinePrompt)).getResult().getOutput().getText();
            String json = extractJson(raw);
            JsonNode root = objectMapper.readTree(json);
            String title = root.path("title").asText("");
            if (!StringUtils.hasText(title)) {
                title = StringUtils.hasText(titleHint) ? titleHint.trim() : "演示文稿";
            }
            ObjectNode slidesRoot = objectMapper.createObjectNode();
            if (root.has("slides")) {
                slidesRoot.set("slides", root.get("slides"));
            } else {
                slidesRoot.set("slides", root);
            }
            String slidesJson = objectMapper.writeValueAsString(slidesRoot);
            log.info("PPT from description: title={}, slidesJsonLen={}", title, slidesJson.length());
            return outlinePptxService.generate(title, slidesJson);
        } catch (Exception e) {
            log.warn("PPT from description failed: {}", e.getMessage());
            return "按描述生成 PPT 失败：" + e.getMessage()
                    + "。可改用 generateOutlinePptx，并自行提供 slidesJson。";
        }
    }

    private String extractJson(String raw) throws Exception {
        if (!StringUtils.hasText(raw)) {
            throw new IllegalStateException("模型未返回大纲");
        }
        String t = raw.trim();
        if (t.startsWith("```")) {
            int nl = t.indexOf('\n');
            if (nl > 0) {
                t = t.substring(nl + 1);
            }
            int fence = t.lastIndexOf("```");
            if (fence >= 0) {
                t = t.substring(0, fence);
            }
            t = t.trim();
        }
        int start = t.indexOf('{');
        int end = t.lastIndexOf('}');
        if (start >= 0 && end > start) {
            t = t.substring(start, end + 1);
        }
        objectMapper.readTree(t);
        return t;
    }
}
