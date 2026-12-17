package com.example.officeagent.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 插件市场雏形：日历/邮件/知识库/生图 可开关。
 */
@Service
public class PluginRegistryService {

    private final Map<String, Boolean> plugins = new ConcurrentHashMap<>();

    public PluginRegistryService() {
        plugins.put("calendar", true);
        plugins.put("mail", true);
        plugins.put("knowledge", true);
        plugins.put("image", true);
        plugins.put("feishu", true);
        plugins.put("erp_mock", true);
        plugins.put("crm_mock", true);
    }

    public List<Map<String, Object>> list() {
        List<Map<String, Object>> list = new ArrayList<>();
        list.add(item("calendar", "日程插件", "listCalendar / createEvent", plugins.get("calendar")));
        list.add(item("mail", "邮件插件", "sendEmail SMTP 真发", plugins.get("mail")));
        list.add(item("knowledge", "知识库插件", "knowledgeSearch / 制度问答", plugins.get("knowledge")));
        list.add(item("image", "生图插件", "generateAiImage 万相", plugins.get("image")));
        list.add(item("feishu", "飞书插件", "消息与远端日历", plugins.get("feishu")));
        list.add(item("erp_mock", "ERP 模拟源", "应收账龄跨系统", plugins.get("erp_mock")));
        list.add(item("crm_mock", "CRM 模拟源", "商机漏斗", plugins.get("crm_mock")));
        return list;
    }

    /**
     * 查询指定插件是否已启用。
     * <p>核心流程：
     * <ol>
     *   <li>从 plugins 映射表查找 key</li>
     *   <li>未注册 key 默认视为启用（true）</li>
     * </ol>
     */
    public boolean isEnabled(String key) {
        return Boolean.TRUE.equals(plugins.getOrDefault(key, true));
    }

    /**
     * 切换指定插件的启用/禁用状态。
     * <p>核心流程：
     * <ol>
     *   <li>校验 key 是否存在于 plugins 映射表</li>
     *   <li>未知 key 返回 ok=false 与 error</li>
     *   <li>更新状态并返回 ok、key、enabled</li>
     * </ol>
     */
    public Map<String, Object> setEnabled(String key, boolean enabled) {
        if (!plugins.containsKey(key)) {
            return Map.of("ok", false, "error", "未知插件: " + key);
        }
        plugins.put(key, enabled);
        return Map.of("ok", true, "key", key, "enabled", enabled);
    }

    public String listText() {
        StringBuilder sb = new StringBuilder("【插件市场】\n");
        for (Map<String, Object> p : list()) {
            sb.append(Boolean.TRUE.equals(p.get("enabled")) ? "✅ " : "⛔ ")
                    .append(p.get("key")).append(" · ").append(p.get("name"))
                    .append(" — ").append(p.get("desc")).append("\n");
        }
        sb.append("切换：在 /plugins 页面开关，或 setPluginEnabled。");
        return sb.toString().trim();
    }

    private static Map<String, Object> item(String key, String name, String desc, Boolean enabled) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("key", key);
        m.put("name", name);
        m.put("desc", desc);
        m.put("enabled", enabled);
        return m;
    }
}
