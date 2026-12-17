package com.example.officeagent.service;

import com.example.officeagent.domain.Models.ArtifactView;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.poi.sl.usermodel.TextParagraph;
import org.apache.poi.xslf.usermodel.XMLSlideShow;
import org.apache.poi.xslf.usermodel.XSLFSlide;
import org.apache.poi.xslf.usermodel.XSLFTextBox;
import org.apache.poi.xslf.usermodel.XSLFTextParagraph;
import org.apache.poi.xslf.usermodel.XSLFTextRun;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.awt.Color;
import java.awt.Dimension;
import java.awt.Rectangle;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * 通用大纲 PPT 生成：按 JSON 幻灯片结构渲染 PPTX 并落盘。
 */
@Service
public class OutlinePptxService {

    private final ArtifactStorageService storage;
    private final ObjectMapper objectMapper;

    public OutlinePptxService(ArtifactStorageService storage, ObjectMapper objectMapper) {
        this.storage = storage;
        this.objectMapper = objectMapper;
    }

    /**
     * 根据标题与 slidesJson 大纲生成通用 PPTX 文件。
     * <p>核心流程：
     * <ol>
     *   <li>校验 title 与 slidesJson，解析为 SlideOutline 列表</li>
     *   <li>创建封面页 + 逐页标题与 bullet 要点</li>
     *   <li>以 PPTX_OUTLINE 类型落盘并返回 toolResultText</li>
     * </ol>
     */
    public String generate(String title, String slidesJson) {
        if (!StringUtils.hasText(title)) {
            return "PPT 标题不能为空。";
        }
        if (!StringUtils.hasText(slidesJson)) {
            return "slidesJson 不能为空，请传入 JSON：{\"slides\":[{\"title\":\"页标题\",\"bullets\":[\"要点1\"]}]}";
        }
        List<SlideOutline> slides;
        try {
            slides = parseSlides(slidesJson);
        } catch (Exception e) {
            return "slidesJson 解析失败：" + e.getMessage()
                    + "。期望格式：{\"slides\":[{\"title\":\"...\",\"bullets\":[\"...\"]}]}";
        }
        if (slides.isEmpty()) {
            return "大纲为空，请至少提供一页幻灯片。";
        }

        try (XMLSlideShow ppt = new XMLSlideShow()) {
            ppt.setPageSize(new Dimension(1280, 720));

            XSLFSlide cover = ppt.createSlide();
            addText(cover, title.trim(), 60, 250, 1160, 90, 40, true, new Color(15, 23, 42));
            addText(cover, "生成时间：" + LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")),
                    60, 360, 800, 40, 18, false, new Color(100, 116, 139));

            int idx = 1;
            for (SlideOutline s : slides) {
                XSLFSlide slide = ppt.createSlide();
                String pageTitle = StringUtils.hasText(s.title()) ? s.title() : ("第 " + idx + " 页");
                addText(slide, pageTitle, 40, 40, 1200, 60, 30, true, new Color(15, 23, 42));
                StringBuilder body = new StringBuilder();
                for (String b : s.bullets()) {
                    if (StringUtils.hasText(b)) {
                        body.append("• ").append(b.trim()).append("\n");
                    }
                }
                if (body.isEmpty()) {
                    body.append("（本页无要点）");
                }
                addText(slide, body.toString(), 40, 120, 1200, 520, 22, false, new Color(51, 65, 85));
                idx++;
            }

            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            ppt.write(bos);
            String fileTitle = title.trim();
            ArtifactView view = storage.save(
                    ArtifactStorageService.KIND_PPTX_OUTLINE,
                    fileTitle,
                    fileTitle.replaceAll("[\\\\/:*?\"<>|\\s]", "_") + ".pptx",
                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                    bos.toByteArray(),
                    null,
                    slidesJson.length() > 1800 ? slidesJson.substring(0, 1800) : slidesJson);
            return storage.toolResultText(view);
        } catch (Exception e) {
            return "通用 PPT 生成失败：" + e.getMessage();
        }
    }

    private List<SlideOutline> parseSlides(String slidesJson) throws Exception {
        JsonNode root = objectMapper.readTree(slidesJson);
        JsonNode arr = root.has("slides") ? root.get("slides") : root;
        List<SlideOutline> list = new ArrayList<>();
        if (arr.isArray()) {
            for (JsonNode n : arr) {
                list.add(toSlide(n));
            }
        } else if (arr.isObject()) {
            list.add(toSlide(arr));
        }
        return list;
    }

    private SlideOutline toSlide(JsonNode n) {
        String t = n.path("title").asText("");
        List<String> bullets = new ArrayList<>();
        JsonNode b = n.get("bullets");
        if (b != null && b.isArray()) {
            for (JsonNode x : b) {
                bullets.add(x.asText());
            }
        } else if (n.has("content")) {
            bullets.add(n.path("content").asText());
        }
        return new SlideOutline(t, bullets);
    }

    private void addText(XSLFSlide slide, String text, int x, int y, int w, int h,
                         double fontSize, boolean bold, Color color) {
        XSLFTextBox box = slide.createTextBox();
        box.setAnchor(new Rectangle(x, y, w, h));
        for (String line : text.split("\n")) {
            XSLFTextParagraph p = box.addNewTextParagraph();
            p.setTextAlign(TextParagraph.TextAlign.LEFT);
            XSLFTextRun run = p.addNewTextRun();
            run.setText(line);
            run.setFontSize(fontSize);
            run.setBold(bold);
            run.setFontFamily("微软雅黑");
            run.setFontColor(color);
        }
    }

    private record SlideOutline(String title, List<String> bullets) {
    }
}
