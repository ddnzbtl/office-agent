package com.example.officeagent.service;

import com.example.officeagent.util.PiiMasker;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * 敏感操作护栏 + 外发合规检查。
 */
@Service
public class ComplianceGuardService {

    private static final BigDecimal LARGE_AMOUNT = new BigDecimal("50000");
    private static final Pattern SENSITIVE = Pattern.compile(
            "机密|绝密|内部资料|不要外传|身份证|银行卡|密码|口令|薪资明细");

    /**
     * 外发前的合规护栏检查：大额、群发、敏感词与证件号扫描。
     * <p>核心流程：
     * <ol>
     *   <li>拼接 subject、body、artifactSummary 为待检文本</li>
     *   <li>按金额阈值、收件人数、敏感词/手机号/身份证规则判定 blocks 与 warnings</li>
     *   <li>生成脱敏预览 maskedPreview，返回 blocked/ok 状态</li>
     * </ol>
     */
    public Map<String, Object> checkOutbound(String subject, String body, String artifactSummary,
                                             BigDecimal amountHint, int recipientCount,
                                             boolean dualConfirmed, boolean delayedOk) {
        Map<String, Object> result = new LinkedHashMap<>();
        List<String> blocks = new ArrayList<>();
        List<String> warnings = new ArrayList<>();

        String text = (subject == null ? "" : subject) + "\n" + (body == null ? "" : body)
                + "\n" + (artifactSummary == null ? "" : artifactSummary);

        if (amountHint != null && amountHint.compareTo(LARGE_AMOUNT) >= 0 && !dualConfirmed) {
            blocks.add("超大金额护栏：金额 ≥ " + LARGE_AMOUNT + " 元，需双人确认（dualConfirm=true）。");
        }
        if (recipientCount >= 5 && !dualConfirmed) {
            blocks.add("群发护栏：收件人数 ≥ 5，强制双人确认。");
        }
        if (recipientCount >= 3 && !delayedOk) {
            warnings.add("建议延迟发送：多收件人场景可先 delaySend=true 进入 5 分钟延迟队列（演示）。");
        }
        if (SENSITIVE.matcher(text).find()) {
            warnings.add("合规扫描：正文/附件摘要含敏感词，已建议脱敏后再发。");
        }
        if (Pattern.compile("1[3-9]\\d{9}").matcher(text).find()
                || Pattern.compile("\\d{17}[0-9Xx]").matcher(text).find()) {
            warnings.add("合规扫描：疑似手机号/身份证，外发前将自动脱敏。");
        }

        String masked = PiiMasker.mask(text);
        result.put("blocked", !blocks.isEmpty());
        result.put("blocks", blocks);
        result.put("warnings", warnings);
        result.put("maskedPreview", masked.length() > 300 ? masked.substring(0, 300) + "…" : masked);
        result.put("ok", blocks.isEmpty());
        return result;
    }

    /**
     * 对任意文本执行合规扫描并返回可读检查结果与脱敏预览。
     * <p>核心流程：
     * <ol>
     *   <li>委托 checkOutbound 执行完整合规规则链</li>
     *   <li>格式化 warnings 列表或「未发现风险」提示</li>
     *   <li>附加 maskedPreview 脱敏预览</li>
     * </ol>
     */
    public String scanText(String text) {
        Map<String, Object> r = checkOutbound("", text, "", null, 1, true, true);
        StringBuilder sb = new StringBuilder("【合规检查】\n");
        @SuppressWarnings("unchecked")
        List<String> warnings = (List<String>) r.get("warnings");
        if (warnings == null || warnings.isEmpty()) {
            sb.append("未发现敏感词/证件号风险（或已通过脱敏规则）。\n");
        } else {
            warnings.forEach(w -> sb.append("- ").append(w).append("\n"));
        }
        sb.append("脱敏预览：\n").append(r.get("maskedPreview"));
        return sb.toString();
    }

    /**
     * 查询当前金额与收件人配置下的护栏状态（拦截或通过）。
     * <p>核心流程：
     * <ol>
     *   <li>以测试参数调用 checkOutbound</li>
     *   <li>blocked 时返回拦截原因列表</li>
     *   <li>通过时返回「护栏通过」及 warnings 提示</li>
     * </ol>
     */
    public String guardrailStatus(BigDecimal amount, int recipients, boolean dualConfirm) {
        Map<String, Object> r = checkOutbound("test", "body", "", amount, recipients, dualConfirm, false);
        @SuppressWarnings("unchecked")
        List<String> blocks = (List<String>) r.get("blocks");
        @SuppressWarnings("unchecked")
        List<String> warnings = (List<String>) r.get("warnings");
        if (Boolean.TRUE.equals(r.get("blocked"))) {
            return "【护栏拦截】\n" + String.join("\n", blocks == null ? List.of() : blocks);
        }
        return "【护栏通过】可继续发送。"
                + (warnings != null && !warnings.isEmpty()
                ? "\n提示：" + String.join("；", warnings) : "");
    }

    /**
     * 对外发正文执行 PII 脱敏，发送前最后一道安全处理。
     * <p>核心流程：
     * <ol>
     *   <li>body 为空则原样返回</li>
     *   <li>否则调用 PiiMasker.mask 脱敏手机号、身份证等</li>
     * </ol>
     */
    public String maskForSend(String body) {
        return StringUtils.hasText(body) ? PiiMasker.mask(body) : body;
    }
}
