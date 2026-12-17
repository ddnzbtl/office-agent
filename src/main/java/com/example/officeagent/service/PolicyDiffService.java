package com.example.officeagent.service;

import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * 制度变更 diff：新旧版摘要对比。
 */
@Service
public class PolicyDiffService {

    private final OfficeRepository repository;

    public PolicyDiffService(OfficeRepository repository) {
        this.repository = repository;
    }

    public String diff(String docKey, String oldContent, String newContent) {
        String oldText = oldContent == null ? "" : oldContent;
        String newText = newContent;
        if (!StringUtils.hasText(newText) && StringUtils.hasText(docKey)) {
            newText = repository.findKnowledgeContent(docKey.trim()).orElse("");
        }
        if (!StringUtils.hasText(newText)) {
            return "未找到新版内容，请提供 newContent 或有效 docKey。";
        }

        List<String> oldLines = lines(oldText);
        List<String> newLines = lines(newText);
        List<String> added = new ArrayList<>();
        List<String> removed = new ArrayList<>();
        for (String n : newLines) {
            if (n.length() > 8 && oldLines.stream().noneMatch(o -> similar(o, n))) {
                added.add(n);
            }
        }
        for (String o : oldLines) {
            if (o.length() > 8 && newLines.stream().noneMatch(n -> similar(n, o))) {
                removed.add(o);
            }
        }

        StringBuilder sb = new StringBuilder("【制度变更 Diff】");
        if (StringUtils.hasText(docKey)) sb.append(docKey);
        sb.append("\n新增要点：\n");
        if (added.isEmpty()) sb.append("- （未检出显著新增）\n");
        else added.stream().limit(8).forEach(a -> sb.append("+ ").append(clip(a)).append("\n"));
        sb.append("删除/弱化：\n");
        if (removed.isEmpty()) sb.append("- （未检出显著删除）\n");
        else removed.stream().limit(8).forEach(r -> sb.append("- ").append(clip(r)).append("\n"));
        sb.append("\n摘要：新版 ").append(newLines.size()).append(" 段 / 旧版 ")
                .append(oldLines.size()).append(" 段；新增 ").append(added.size())
                .append(" / 删除 ").append(removed.size()).append("。");
        return sb.toString();
    }

    private static List<String> lines(String text) {
        return Arrays.stream(text.split("\\R"))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !s.startsWith("#"))
                .collect(Collectors.toList());
    }

    private static boolean similar(String a, String b) {
        if (a.equals(b)) return true;
        if (a.length() < 12 || b.length() < 12) return false;
        return a.contains(b.substring(0, Math.min(12, b.length())))
                || b.contains(a.substring(0, Math.min(12, a.length())));
    }

    private static String clip(String s) {
        return s.length() > 80 ? s.substring(0, 80) + "…" : s;
    }
}
