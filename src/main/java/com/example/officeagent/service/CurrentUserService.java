package com.example.officeagent.service;

import com.example.officeagent.config.OfficeAgentProperties;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 登录账号 ↔ 工号 / 角色绑定（权限沙箱与审计同源）。
 */
@Service
public class CurrentUserService {

    private final OfficeAgentProperties properties;

    public CurrentUserService(OfficeAgentProperties properties) {
        this.properties = properties;
    }

    /**
     * 返回系统内置的登录账号与工号/角色绑定映射表（权限沙箱与审计同源）。
     * <p>核心流程：
     * <ol>
     *   <li>读取配置中的 admin/user 演示账号并写入绑定</li>
     *   <li>追加 liming、wangfang、zhang 等演示员工映射</li>
     *   <li>以 LinkedHashMap 保持固定顺序返回</li>
     * </ol>
     */
    public Map<String, AccountBinding> bindings() {
        Map<String, AccountBinding> map = new LinkedHashMap<>();
        OfficeAgentProperties.Security sec = properties.getSecurity();
        map.put(sec.getAdminUsername(), new AccountBinding(
                sec.getAdminUsername(), "E0002", "ADMIN", "系统管理员", "ADMIN"));
        map.put(sec.getUserUsername(), new AccountBinding(
                sec.getUserUsername(), "E0001", "EMPLOYEE", "系统演示", "USER"));
        // 额外演示：销售/经理（可在 Security 中启用，此处仅映射表）
        map.put("liming", new AccountBinding("liming", "E1002", "MANAGER", "李明", "USER"));
        map.put("wangfang", new AccountBinding("wangfang", "E1003", "SALES", "王芳", "USER"));
        map.put("zhang", new AccountBinding("zhang", "E1001", "DIRECTOR", "张总监", "USER"));
        return map;
    }

    /**
     * 解析当前 Spring Security 登录用户并返回账号绑定信息。
     * <p>核心流程：
     * <ol>
     *   <li>从 SecurityContext 读取 Authentication，未登录则返回匿名绑定</li>
     *   <li>按 username 在 bindings 映射表中查找预置工号与角色</li>
     *   <li>合并实际 GrantedAuthority 后返回 AccountBinding</li>
     * </ol>
     */
    public AccountBinding current() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || "anonymousUser".equals(auth.getPrincipal())) {
            return new AccountBinding("anonymous", "E0001", "EMPLOYEE", "匿名", "ANON");
        }
        String username = auth.getName();
        AccountBinding bound = bindings().get(username);
        if (bound != null) {
            return bound.withAuthorities(auth.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority).collect(Collectors.joining(",")));
        }
        return new AccountBinding(username, "E0001", "EMPLOYEE", username, "USER");
    }

    /**
     * 解析当前请求应使用的有效工号，用于数据权限沙箱与审计归因。
     * <p>核心流程：
     * <ol>
     *   <li>获取 current() 绑定信息</li>
     *   <li>管理员且 clientHint 非空时允许代查指定工号</li>
     *   <li>普通用户强制返回本人 empNo，忽略 clientHint</li>
     * </ol>
     */
    public String resolveEmpNo(String clientHint) {
        AccountBinding me = current();
        // 管理员可代查他人工号（沙箱演示）；普通用户强制绑定本人
        if (me.hasRole("ADMIN") && StringUtils.hasText(clientHint)) {
            return clientHint.trim();
        }
        return me.empNo();
    }

    /**
     * 组装当前用户档案信息，供前端展示权限与绑定关系。
     * <p>核心流程：
     * <ol>
     *   <li>读取 current() 的 username、empNo、roleCode、displayName、authorities</li>
     *   <li>标注 canOverrideEmpNo 是否允许管理员代查</li>
     *   <li>附带全部 bindings 列表供账号切换演示</li>
     * </ol>
     */
    public Map<String, Object> profile() {
        AccountBinding me = current();
        Map<String, Object> m = new HashMap<>();
        m.put("username", me.username());
        m.put("empNo", me.empNo());
        m.put("roleCode", me.roleCode());
        m.put("displayName", me.displayName());
        m.put("authorities", me.authorities());
        m.put("canOverrideEmpNo", me.hasRole("ADMIN"));
        m.put("bindings", bindings().values().stream().map(AccountBinding::toMap).toList());
        return m;
    }

    public record AccountBinding(String username, String empNo, String roleCode,
                                 String displayName, String authorities) {
        AccountBinding withAuthorities(String auth) {
            return new AccountBinding(username, empNo, roleCode, displayName, auth);
        }

        boolean hasRole(String role) {
            String a = authorities == null ? "" : authorities;
            return a.contains("ROLE_" + role) || a.contains(role);
        }

        Map<String, Object> toMap() {
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("username", username);
            m.put("empNo", empNo);
            m.put("roleCode", roleCode);
            m.put("displayName", displayName);
            return m;
        }
    }
}
