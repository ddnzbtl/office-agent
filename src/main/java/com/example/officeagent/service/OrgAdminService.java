package com.example.officeagent.service;

import com.example.officeagent.domain.DeptUpsertRequest;
import com.example.officeagent.domain.EmployeeUpsertRequest;
import com.example.officeagent.domain.Models.Dept;
import com.example.officeagent.domain.Models.Employee;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.Set;

@Service
public class OrgAdminService {

    private static final Set<String> ROLE_CODES = Set.of(
            "DIRECTOR", "MANAGER", "SALES", "EMPLOYEE", "HR", "FINANCE", "ADMIN_STAFF", "ADMIN");
    private static final Set<String> STATUSES = Set.of("ACTIVE", "INACTIVE");

    private final OfficeRepository repository;

    public OrgAdminService(OfficeRepository repository) {
        this.repository = repository;
    }

    public List<Employee> listEmployees(boolean includeInactive) {
        return repository.listEmployees(includeInactive);
    }

    public Employee getEmployee(long id) {
        return repository.findEmployeeById(id)
                .orElseThrow(() -> new IllegalArgumentException("员工不存在：" + id));
    }

    public Employee createEmployee(EmployeeUpsertRequest req) {
        validateEmployee(req, null);
        long id = repository.insertEmployee(
                req.getEmpNo().trim(),
                req.getName().trim(),
                blankToNull(req.getTitle()),
                req.getDeptId(),
                req.getEmail().trim(),
                blankToNull(req.getFeishuOpenId()),
                blankToNull(req.getPhone()),
                normalizeRole(req.getRoleCode()),
                normalizeStatus(req.getStatus()));
        return getEmployee(id);
    }

    public Employee updateEmployee(long id, EmployeeUpsertRequest req) {
        getEmployee(id);
        validateEmployee(req, id);
        int n = repository.updateEmployee(
                id,
                req.getEmpNo().trim(),
                req.getName().trim(),
                blankToNull(req.getTitle()),
                req.getDeptId(),
                req.getEmail().trim(),
                blankToNull(req.getFeishuOpenId()),
                blankToNull(req.getPhone()),
                normalizeRole(req.getRoleCode()),
                normalizeStatus(req.getStatus()));
        if (n <= 0) {
            throw new IllegalArgumentException("更新失败：" + id);
        }
        return getEmployee(id);
    }

    public Employee deactivateEmployee(long id) {
        getEmployee(id);
        repository.updateEmployeeStatus(id, "INACTIVE");
        return getEmployee(id);
    }

    public Employee activateEmployee(long id) {
        getEmployee(id);
        repository.updateEmployeeStatus(id, "ACTIVE");
        return getEmployee(id);
    }

    public List<Dept> listDepts() {
        return repository.listDepts();
    }

    public Dept getDept(long id) {
        return repository.findDeptById(id)
                .orElseThrow(() -> new IllegalArgumentException("部门不存在：" + id));
    }

    public Dept createDept(DeptUpsertRequest req) {
        validateDept(req, null);
        long id = repository.insertDept(
                req.getCode().trim(),
                req.getName().trim(),
                req.getParentId(),
                blankToNull(req.getRegion()));
        return getDept(id);
    }

    public Dept updateDept(long id, DeptUpsertRequest req) {
        getDept(id);
        validateDept(req, id);
        if (req.getParentId() != null && req.getParentId() == id) {
            throw new IllegalArgumentException("上级部门不能是自己");
        }
        int n = repository.updateDept(
                id,
                req.getCode().trim(),
                req.getName().trim(),
                req.getParentId(),
                blankToNull(req.getRegion()));
        if (n <= 0) {
            throw new IllegalArgumentException("更新失败：" + id);
        }
        return getDept(id);
    }

    private void validateEmployee(EmployeeUpsertRequest req, Long excludeId) {
        if (req == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        if (!StringUtils.hasText(req.getEmpNo())) {
            throw new IllegalArgumentException("工号不能为空");
        }
        if (!StringUtils.hasText(req.getName())) {
            throw new IllegalArgumentException("姓名不能为空");
        }
        if (req.getDeptId() == null) {
            throw new IllegalArgumentException("部门不能为空");
        }
        if (!StringUtils.hasText(req.getEmail())) {
            throw new IllegalArgumentException("邮箱不能为空");
        }
        String email = req.getEmail().trim();
        if (!email.matches("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$")) {
            throw new IllegalArgumentException("邮箱格式不正确");
        }
        if (repository.findDeptById(req.getDeptId()).isEmpty()) {
            throw new IllegalArgumentException("部门不存在：" + req.getDeptId());
        }
        if (repository.existsEmpNo(req.getEmpNo().trim(), excludeId)) {
            throw new IllegalArgumentException("工号已存在：" + req.getEmpNo().trim());
        }
        if (repository.existsEmail(email, excludeId)) {
            throw new IllegalArgumentException("邮箱已存在：" + email);
        }
        normalizeRole(req.getRoleCode());
        normalizeStatus(req.getStatus());
    }

    private void validateDept(DeptUpsertRequest req, Long excludeId) {
        if (req == null) {
            throw new IllegalArgumentException("请求体不能为空");
        }
        if (!StringUtils.hasText(req.getCode())) {
            throw new IllegalArgumentException("部门编码不能为空");
        }
        if (!StringUtils.hasText(req.getName())) {
            throw new IllegalArgumentException("部门名称不能为空");
        }
        if (req.getParentId() != null && repository.findDeptById(req.getParentId()).isEmpty()) {
            throw new IllegalArgumentException("上级部门不存在：" + req.getParentId());
        }
        if (repository.existsDeptCode(req.getCode().trim(), excludeId)) {
            throw new IllegalArgumentException("部门编码已存在：" + req.getCode().trim());
        }
    }

    private static String normalizeRole(String role) {
        String r = StringUtils.hasText(role) ? role.trim().toUpperCase() : "EMPLOYEE";
        if (!ROLE_CODES.contains(r)) {
            throw new IllegalArgumentException("不支持的角色：" + role + "，可选 " + ROLE_CODES);
        }
        return r;
    }

    private static String normalizeStatus(String status) {
        String s = StringUtils.hasText(status) ? status.trim().toUpperCase() : "ACTIVE";
        if (!STATUSES.contains(s)) {
            throw new IllegalArgumentException("状态只能是 ACTIVE 或 INACTIVE");
        }
        return s;
    }

    private static String blankToNull(String s) {
        return StringUtils.hasText(s) ? s.trim() : null;
    }
}
