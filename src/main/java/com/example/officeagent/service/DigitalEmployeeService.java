package com.example.officeagent.service;

import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * 数字员工名片：Agent 起名、头像、职责。
 */
@Service
public class DigitalEmployeeService {

    private final Map<String, Object> profile = new ConcurrentHashMap<>();

    public DigitalEmployeeService() {
        profile.put("name", "小办");
        profile.put("title", "智能办公数字员工");
        profile.put("avatar", "OA");
        profile.put("motto", "取真数 · 写好材料 · 办妥流程");
        profile.put("scope", "销售取数、汇报 PPT、邮件触达、审批草稿、知识问答、异常雷达");
        profile.put("ownerDept", "数字化中心");
    }

    public Map<String, Object> get() {
        return new LinkedHashMap<>(profile);
    }

    /**
     * 更新数字员工名片字段，仅覆盖非空入参。
     * <p>核心流程：
     * <ol>
     *   <li>逐字段校验 name/title/avatar/motto/scope 非 blank</li>
     *   <li>写入内存 profile 映射</li>
     *   <li>返回更新后的完整名片 Map</li>
     * </ol>
     */
    public Map<String, Object> update(String name, String title, String avatar, String motto, String scope) {
        if (name != null && !name.isBlank()) profile.put("name", name.trim());
        if (title != null && !title.isBlank()) profile.put("title", title.trim());
        if (avatar != null && !avatar.isBlank()) profile.put("avatar", avatar.trim());
        if (motto != null && !motto.isBlank()) profile.put("motto", motto.trim());
        if (scope != null && !scope.isBlank()) profile.put("scope", scope.trim());
        return get();
    }

    /**
     * 生成数字员工名片的可读文本，供 Agent 展示给用户。
     * <p>核心流程：
     * <ol>
     *   <li>调用 get() 获取当前名片字段</li>
     *   <li>格式化姓名、职位、座右铭、职责、归属部门</li>
     * </ol>
     */
    public String cardText() {
        Map<String, Object> p = get();
        return "【数字员工名片】\n"
                + "姓名：" + p.get("name") + "（" + p.get("avatar") + "）\n"
                + "职位：" + p.get("title") + "\n"
                + "座右铭：" + p.get("motto") + "\n"
                + "职责：" + p.get("scope") + "\n"
                + "归属：" + p.get("ownerDept");
    }
}
