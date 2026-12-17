package com.example.officeagent.tool;

import com.example.officeagent.agent.StepLogContext;
import com.example.officeagent.domain.Models.ArtifactView;
import com.example.officeagent.service.ArtifactStorageService;
import com.example.officeagent.service.VisionUnderstandService;
import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.nio.file.Files;
import java.util.Map;

/**
 * 通用视觉对话工具：对已上传图片做描述与追问（类 ChatGPT 看图）。
 */
@Component
public class VisionTool {

    private final ArtifactStorageService storage;
    private final VisionUnderstandService visionUnderstandService;

    public VisionTool(ArtifactStorageService storage, VisionUnderstandService visionUnderstandService) {
        this.storage = storage;
        this.visionUnderstandService = visionUnderstandService;
    }

    /**
     * 对用户已上传图片进行视觉理解或追问。
     * <p>核心流程：
     * <ol>
     *   <li>经 StepLogContext 记录 artifactNo，校验编号非空</li>
     *   <li>从 ArtifactStorageService 加载产物字节与 MIME 类型</li>
     *   <li>委托 VisionUnderstandService.understand 调用多模态模型并拼接下载预览链接</li>
     * </ol>
     */
    @Tool(description = "对用户已上传的图片进行视觉理解或追问。"
            + "当用户问「这张图是什么」「图片里有什么字」「左边是什么」等，且已知 artifactNo 时必须调用。"
            + "不要编造画面内容。普通闲聊看图、非销售单据场景都用本工具。")
    public String askAboutImage(
            @ToolParam(description = "上传图片的附件编号，如 ART20260726…") String artifactNo,
            @ToolParam(description = "用户问题，如：详细描述画面 / 读出图中文字 / 这张图适合做什么配文") String question) {
        return StepLogContext.run("askAboutImage", "artifactNo=" + artifactNo, () -> {
            if (!StringUtils.hasText(artifactNo)) {
                return "artifactNo 不能为空。请使用上传接口返回的附件编号。";
            }
            ArtifactView view = storage.find(artifactNo.trim()).orElse(null);
            if (view == null) {
                return "未找到附件：" + artifactNo + "。请确认用户刚上传的图片编号。";
            }
            try {
                byte[] bytes = Files.readAllBytes(storage.resolveFile(view));
                String mime = StringUtils.hasText(view.mimeType()) ? view.mimeType() : "image/png";
                String q = StringUtils.hasText(question)
                        ? question.trim()
                        : "请详细描述这张图片的内容，并给出可继续追问的要点。";
                Map<String, Object> r = visionUnderstandService.understand(bytes, mime, q);
                if (!Boolean.TRUE.equals(r.get("ok"))) {
                    return "视觉追问失败：" + r.getOrDefault("error", "未知错误");
                }
                return "【图片 " + view.artifactNo() + " 视觉回答】\n" + r.get("text")
                        + "\n\n请用自然口语回复用户，并可再提 1～2 个追问引导继续对话。"
                        + "\n下载预览：" + storage.downloadUrl(view.artifactNo());
            } catch (Exception e) {
                return "读取图片失败：" + e.getMessage();
            }
        });
    }
}
