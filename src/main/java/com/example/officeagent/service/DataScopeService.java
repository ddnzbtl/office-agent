package com.example.officeagent.service;

import com.example.officeagent.agent.RequestContext;
import com.example.officeagent.domain.Models.Employee;
import com.example.officeagent.domain.Models.RegionSummary;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Optional;
import java.util.Set;

/**
 * 权限沙箱：按工号角色限制销售数据可见区域。
 * DIRECTOR/ADMIN 看全国；SALES/MANAGER 仅看本部门区域。
 */
@Service
public class DataScopeService {

    private static final Set<String> NATIONAL = Set.of("DIRECTOR", "ADMIN", "FINANCE", "HR");

    private final OfficeRepository repository;

    public DataScopeService(OfficeRepository repository) {
        this.repository = repository;
    }

    /**
     * 根据当前用户角色与部门，将请求区域收窄为有效可见范围。
     * <p>核心流程：
     * <ol>
     *   <li>从 RequestContext 取工号，查询员工角色与部门</li>
     *   <li>DIRECTOR/ADMIN 等全国角色直接返回 normalize 后的请求区域</li>
     *   <li>销售/经理角色强制返回本部门所属区域（沙箱收窄）</li>
     * </ol>
     */
    public String resolveEffectiveRegion(String requestedRegion) {
        String empNo = RequestContext.userEmpNo();
        Optional<Employee> emp = StringUtils.hasText(empNo)
                ? repository.findEmployeeByEmpNo(empNo.trim())
                : Optional.empty();
        if (emp.isEmpty()) {
            return normalize(requestedRegion);
        }
        String role = emp.get().roleCode() == null ? "" : emp.get().roleCode().toUpperCase();
        if (NATIONAL.contains(role)) {
            return normalize(requestedRegion);
        }
        // 销售/经理：强制本区
        String deptRegion = findDeptRegion(emp.get().deptId());
        if (!StringUtils.hasText(deptRegion)) {
            return normalize(requestedRegion);
        }
        String req = normalize(requestedRegion);
        if ("全国".equals(req) || !deptRegion.equals(req)) {
            return deptRegion; // 沙箱收窄
        }
        return deptRegion;
    }

    /**
     * 生成当前用户数据权限沙箱的可读说明文本。
     * <p>核心流程：
     * <ol>
     *   <li>查询当前工号对应员工与角色</li>
     *   <li>全国可见角色返回「全国可见」提示</li>
     *   <li>受限角色返回仅可查看的本部门区域说明</li>
     * </ol>
     */
    public String scopeHint() {
        String empNo = RequestContext.userEmpNo();
        Optional<Employee> emp = StringUtils.hasText(empNo)
                ? repository.findEmployeeByEmpNo(empNo.trim())
                : Optional.empty();
        if (emp.isEmpty()) {
            return "当前工号未绑定员工，按请求区域取数。";
        }
        String role = emp.get().roleCode();
        if (NATIONAL.contains(role == null ? "" : role.toUpperCase())) {
            return "权限：全国可见（角色 " + role + "）";
        }
        String region = findDeptRegion(emp.get().deptId());
        return "权限沙箱：角色 " + role + " 仅可查看「" + region + "」销售数据（请求全国会被收窄）。";
    }

    private String findDeptRegion(Long deptId) {
        if (deptId == null) return "华东";
        return repository.listDepts().stream()
                .filter(d -> deptId.equals(d.id()))
                .map(d -> d.region() == null || d.region().isBlank() ? "华东" : d.region())
                .findFirst()
                .orElse("华东");
    }

    private static String normalize(String region) {
        if (!StringUtils.hasText(region) || "全国".equals(region.trim()) || "ALL".equalsIgnoreCase(region.trim())) {
            return "全国";
        }
        return region.trim();
    }

    /**
     * 按有效区域二次过滤区域汇总行，作为权限沙箱的保险层。
     * <p>核心流程：
     * <ol>
     *   <li>rows 为空或 effectiveRegion 为「全国」时原样返回</li>
     *   <li>否则仅保留 region 等于 effectiveRegion 的行</li>
     * </ol>
     */
    public java.util.List<RegionSummary> filterRows(java.util.List<RegionSummary> rows, String effectiveRegion) {
        if (rows == null || "全国".equals(effectiveRegion)) {
            return rows;
        }
        return rows.stream().filter(r -> effectiveRegion.equals(r.region())).toList();
    }
}
