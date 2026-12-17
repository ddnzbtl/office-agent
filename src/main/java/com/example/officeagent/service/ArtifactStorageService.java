package com.example.officeagent.service;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.agent.RoundSideEffects;
import com.example.officeagent.config.OfficeAgentProperties;
import com.example.officeagent.domain.ArtifactAttachment;
import com.example.officeagent.domain.Models.ArtifactView;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 附件存储服务：统一管理 Agent 生成的 PPT、图表、图片等二进制产物。
 */
@Service
public class ArtifactStorageService {

    public static final String KIND_PPTX_SALES = "PPTX_SALES";
    public static final String KIND_PPTX_OUTLINE = "PPTX_OUTLINE";
    public static final String KIND_PNG_CHART = "PNG_CHART";
    public static final String KIND_PNG_AI = "PNG_AI";
    public static final String KIND_IMAGE_UPLOAD = "IMAGE_UPLOAD";

    private final OfficeRepository repository;
    private final OfficeAgentProperties properties;

    public ArtifactStorageService(OfficeRepository repository, OfficeAgentProperties properties) {
        this.repository = repository;
        this.properties = properties;
    }

    public Path rootDir() throws IOException {
        Path root = Paths.get(properties.getArtifact().getDir()).toAbsolutePath().normalize();
        Files.createDirectories(root);
        return root;
    }

    /**
     * 生成唯一附件编号，格式 ART + 时间戳 + 随机两位数。
     * <p>核心流程：
     * <ol>
     *   <li>取当前 LocalDateTime 格式化为 yyyyMMddHHmmss</li>
     *   <li>拼接 ThreadLocalRandom 生成的 10~98 随机数</li>
     * </ol>
     */
    public String nextArtifactNo() {
        return "ART" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"))
                + ThreadLocalRandom.current().nextInt(10, 99);
    }

    public String downloadUrl(String artifactNo) {
        return "/api/artifacts/" + artifactNo + "/download";
    }

    /**
     * 将二进制内容落盘并登记数据库，同时写入本轮 attachments 副作用。
     * <p>核心流程：
     * <ol>
     *   <li>生成 artifactNo，sanitize 文件名后写入本地 artifact 目录</li>
     *   <li>insertArtifact 记录 kind、title、mimeType、meta 及请求上下文</li>
     *   <li>构造 ArtifactView 并加入 RoundSideEffects.attachments</li>
     * </ol>
     */
    public ArtifactView save(String kind, String title, String fileName, String mimeType,
                             byte[] content, String sourceReportNo, String metaJson) throws IOException {
        String artifactNo = nextArtifactNo();
        String safeName = sanitizeFileName(fileName);
        String relPath = artifactNo + "/" + safeName;
        Path target = rootDir().resolve(relPath);
        Files.createDirectories(target.getParent());
        Files.write(target, content);

        repository.insertArtifact(
                artifactNo, kind, title, safeName, mimeType, relPath,
                sourceReportNo, metaJson,
                RequestContext.userEmpNo(), RequestContext.sessionId(), RequestContext.requestId());

        ArtifactView view = repository.findArtifactByNo(artifactNo).orElseThrow();
        RoundSideEffects.addAttachment(new ArtifactAttachment(
                artifactNo, title, kind, downloadUrl(artifactNo), mimeType, safeName));
        return view;
    }

    /**
     * 按附件编号查询已登记的附件元信息。
     * <p>核心流程：
     * <ol>
     *   <li>artifactNo 为空则返回 Optional.empty()</li>
     *   <li>trim 后委托 repository.findArtifactByNo 查询</li>
     * </ol>
     */
    public Optional<ArtifactView> find(String artifactNo) {
        if (artifactNo == null || artifactNo.isBlank()) {
            return Optional.empty();
        }
        return repository.findArtifactByNo(artifactNo.trim());
    }

    /**
     * 解析附件在本地文件系统中的绝对路径，并校验路径安全。
     * <p>核心流程：
     * <ol>
     *   <li>基于 rootDir 与 view.relPath 拼接目标 Path</li>
     *   <li>normalize 后校验仍在 rootDir 子树内，防止目录穿越</li>
     * </ol>
     */
    public Path resolveFile(ArtifactView view) throws IOException {
        Path file = rootDir().resolve(view.relPath()).normalize();
        if (!file.startsWith(rootDir())) {
            throw new SecurityException("非法路径");
        }
        return file;
    }

    /**
     * 生成供 Agent 工具返回的标准化文本，含编号、类型与下载链接。
     * <p>核心流程：
     * <ol>
     *   <li>拼接 title、artifactNo、kind 与 downloadUrl</li>
     *   <li>提示 Agent 原样展示链接，并说明 sendEmail 时 artifactNos 参数</li>
     * </ol>
     */
    public String toolResultText(ArtifactView view) {
        return "已生成「" + view.title() + "」\n"
                + "编号：" + view.artifactNo() + "\n"
                + "类型：" + view.kind() + "\n"
                + "下载：" + downloadUrl(view.artifactNo()) + "\n"
                + "请在回复中把下载链接原样展示给用户。"
                + "若需邮件发送，调用 sendEmail 时将 artifactNos 设为 " + view.artifactNo() + "。";
    }

    private static String sanitizeFileName(String name) {
        if (name == null || name.isBlank()) {
            return "file.bin";
        }
        return name.replaceAll("[\\\\/:*?\"<>|]", "_").trim();
    }
}
