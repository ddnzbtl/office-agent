package com.example.officeagent.service;

import com.example.officeagent.domain.Models.ArtifactView;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.multipart.MultipartFile;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * 多模态解析：Excel 表格、图片视觉理解、录音占位说明。
 */
@Service
public class MultimodalParseService {

    private final ArtifactStorageService storage;
    private final VisionUnderstandService visionUnderstandService;

    public MultimodalParseService(ArtifactStorageService storage,
                                  VisionUnderstandService visionUnderstandService) {
        this.storage = storage;
        this.visionUnderstandService = visionUnderstandService;
    }

    /**
     * 统一入口解析上传文件，按类型分派到 Excel / 图片 / 音频 / 文本处理。
     * <p>核心流程：
     * <ol>
     *   <li>校验文件非空，记录 fileName、contentType、size 元信息</li>
     *   <li>按扩展名与 MIME 识别 Excel、图片、音频类型并分派</li>
     *   <li>其余按 UTF-8 文本读取（超长截断），返回 extractedText 与 suggestedPrompt</li>
     * </ol>
     */
    public Map<String, Object> parse(MultipartFile file) throws Exception {
        Map<String, Object> result = new LinkedHashMap<>();
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("文件不能为空");
        }
        String name = file.getOriginalFilename() == null ? "upload.bin" : file.getOriginalFilename();
        String lower = name.toLowerCase(Locale.ROOT);
        String contentType = file.getContentType() == null ? "" : file.getContentType();
        result.put("fileName", name);
        result.put("contentType", contentType);
        result.put("size", file.getSize());

        if (lower.endsWith(".xlsx") || lower.endsWith(".xls") || contentType.contains("spreadsheet")) {
            return parseExcel(file, result);
        }
        if (contentType.startsWith("image/") || lower.matches(".*\\.(png|jpg|jpeg|gif|webp|bmp)$")) {
            return parseImage(file, result, name);
        }
        if (contentType.startsWith("audio/") || lower.matches(".*\\.(mp3|wav|m4a|aac|ogg)$")) {
            return parseAudio(file, result, name);
        }
        String text = new String(file.getBytes(), StandardCharsets.UTF_8);
        if (text.length() > 8000) {
            text = text.substring(0, 8000) + "\n…(截断)";
        }
        result.put("kind", "TEXT");
        result.put("summary", "已读取文本文件，可继续让 Agent 润色或生成材料。");
        result.put("extractedText", text);
        result.put("suggestedPrompt", "请基于以下上传文本进行润色（对上汇报口径）：\n" + text);
        return result;
    }

    /**
     * 解析 Excel 首表为 Markdown 表格预览，供 Agent 识别报销单或销售表。
     * <p>核心流程：
     * <ol>
     *   <li>用 POI 打开工作簿，取第一张 Sheet</li>
     *   <li>最多读取 40 行 × 12 列，格式化为 Markdown 管道表</li>
     *   <li>填充 kind=EXCEL、summary 与 suggestedPrompt 后返回</li>
     * </ol>
     */
    private Map<String, Object> parseExcel(MultipartFile file, Map<String, Object> result) throws Exception {
        try (Workbook wb = WorkbookFactory.create(file.getInputStream())) {
            Sheet sheet = wb.getNumberOfSheets() > 0 ? wb.getSheetAt(0) : null;
            if (sheet == null) {
                throw new IllegalArgumentException("Excel 无工作表");
            }
            DataFormatter fmt = new DataFormatter();
            List<String> lines = new ArrayList<>();
            int maxRows = Math.min(sheet.getLastRowNum() + 1, 40);
            for (int r = 0; r < maxRows; r++) {
                Row row = sheet.getRow(r);
                if (row == null) continue;
                List<String> cells = new ArrayList<>();
                int maxCol = Math.min(row.getLastCellNum(), 12);
                for (int c = 0; c < maxCol; c++) {
                    Cell cell = row.getCell(c);
                    cells.add(cell == null ? "" : fmt.formatCellValue(cell).trim());
                }
                while (!cells.isEmpty() && cells.get(cells.size() - 1).isEmpty()) {
                    cells.remove(cells.size() - 1);
                }
                if (!cells.isEmpty()) {
                    lines.add("| " + String.join(" | ", cells) + " |");
                }
            }
            String table = String.join("\n", lines);
            result.put("kind", "EXCEL");
            result.put("sheetName", sheet.getSheetName());
            result.put("rowPreview", lines.size());
            result.put("summary", "已解析 Excel「" + sheet.getSheetName() + "」，预览 "
                    + lines.size() + " 行。可作为报销明细/销售表继续分析。");
            result.put("extractedText", table);
            result.put("suggestedPrompt", "我上传了一份 Excel，内容如下（Markdown 表）。请识别是报销单还是销售表，并给出下一步建议：\n" + table);
            return result;
        }
    }

    /**
     * 解析上传图片：落盘附件并调用视觉模型识别内容。
     * <p>核心流程：
     * <ol>
     *   <li>保存图片为 IMAGE_UPLOAD 附件，获取 artifactNo 与下载链接</li>
     *   <li>调用 VisionUnderstandService 获取描述与 documentLike 标记</li>
     *   <li>按单据类/通用类生成 summary 与 suggestedPrompt；失败时给出降级指引</li>
     * </ol>
     */
    private Map<String, Object> parseImage(MultipartFile file, Map<String, Object> result, String name) throws Exception {
        byte[] bytes = file.getBytes();
        String mime = file.getContentType() == null ? "image/png" : file.getContentType();
        ArtifactView view = storage.save(
                ArtifactStorageService.KIND_IMAGE_UPLOAD,
                "上传图片：" + name,
                name,
                mime,
                bytes,
                null,
                "{\"source\":\"upload\"}");

        Map<String, Object> vision = visionUnderstandService.understand(bytes, mime,
                "请详细描述这张图片：主体、场景、可见文字、风格。用中文。若是发票/报销单/合同等办公单据请明确指出关键字段。");

        result.put("kind", "IMAGE");
        result.put("artifactNo", view.artifactNo());
        result.put("downloadUrl", storage.downloadUrl(view.artifactNo()));

        boolean ok = Boolean.TRUE.equals(vision.get("ok"));
        String description = ok ? String.valueOf(vision.get("text")) : "";
        boolean documentLike = Boolean.TRUE.equals(vision.get("documentLike"));

        if (ok && StringUtils.hasText(description)) {
            result.put("extractedText", description);
            result.put("visionOk", true);
            if (documentLike) {
                result.put("summary", "已识别为办公单据类图片（" + view.artifactNo()
                        + "）。可继续报销/审批流程，也可继续追问图中细节。");
                result.put("suggestedPrompt", buildDocumentPrompt(view.artifactNo(), description));
            } else {
                result.put("summary", "已用视觉模型识别图片内容（" + view.artifactNo()
                        + "）。可继续追问画面细节，或让我改写文案/生图/做 PPT。");
                result.put("suggestedPrompt", buildGeneralVisionPrompt(view.artifactNo(), description));
            }
        } else {
            String err = String.valueOf(vision.getOrDefault("error", "视觉识别暂不可用"));
            result.put("extractedText", "");
            result.put("visionOk", false);
            result.put("summary", "图片已保存为 " + view.artifactNo() + "，但视觉识别失败：" + err
                    + "。仍可描述图片内容后继续对话。");
            result.put("suggestedPrompt", "我上传了一张图片，附件编号 " + view.artifactNo()
                    + "，下载：" + storage.downloadUrl(view.artifactNo())
                    + "。视觉自动识别失败（" + err + "）。"
                    + "请调用 askAboutImage 再试一次；若仍失败，请根据我后续文字描述继续闲聊互动。");
        }
        return result;
    }

    private static String buildGeneralVisionPrompt(String artifactNo, String description) {
        return """
                【已上传图片】附件编号 %s
                【视觉识别结果】
                %s

                请用通俗中文介绍这张图片，并主动提出 2～3 个可继续追问的问题（细节、用途、文案改写等）。
                这与销售数据无关时不要扯销售/报销。用户继续追问画面细节时，调用 askAboutImage，artifactNo=%s。
                """.formatted(artifactNo, description, artifactNo).trim();
    }

    private static String buildDocumentPrompt(String artifactNo, String description) {
        return """
                【已上传单据/截图】附件编号 %s
                【视觉识别结果】
                %s

                请按办公单据处理：列出可识别字段与缺失项，并给出审批草稿或下一步建议。
                用户追问图中文字/细节时调用 askAboutImage，artifactNo=%s。
                """.formatted(artifactNo, description, artifactNo).trim();
    }

    private Map<String, Object> parseAudio(MultipartFile file, Map<String, Object> result, String name) throws Exception {
        ArtifactView view = storage.save(
                "AUDIO_UPLOAD",
                "上传录音：" + name,
                name,
                file.getContentType() == null ? "audio/mpeg" : file.getContentType(),
                file.getBytes(),
                null,
                "{\"source\":\"upload\"}");
        result.put("kind", "AUDIO");
        result.put("artifactNo", view.artifactNo());
        result.put("downloadUrl", storage.downloadUrl(view.artifactNo()));
        result.put("summary", "录音已保存。当前演示环境请优先使用「按住说话」浏览器语音识别；"
                + "也可粘贴转写文本后调用润色/生成纪要。");
        result.put("suggestedPrompt", "以下是会议录音的转写文本（请用户粘贴）。请整理成会议纪要，并提取 Action Item 创建待办：\n");
        return result;
    }
}
