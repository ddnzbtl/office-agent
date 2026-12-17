package com.example.officeagent.service;

import com.example.officeagent.domain.Models.Employee;
import com.example.officeagent.repository.OfficeRepository;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class ContactDirectoryService {

    private final OfficeRepository repository;

    public ContactDirectoryService(OfficeRepository repository) {
        this.repository = repository;
    }

    public Optional<Employee> resolve(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String key = raw.trim()
                .replace("老师", "")
                .replace("同学", "");
        // 常见别名
        if (key.contains("部门总监") || key.equals("总监") || key.contains("销售总监") || key.contains("销售中心总经理")) {
            return repository.findEmployeeByKeyword("张总监")
                    .or(() -> repository.listEmployees().stream()
                            .filter(e -> "DIRECTOR".equals(e.roleCode()))
                            .findFirst());
        }
        if (key.contains("人事") || key.equalsIgnoreCase("HR")) {
            return repository.findEmployeeByKeyword("陈人事");
        }
        if (key.contains("财务")) {
            return repository.findEmployeeByKeyword("刘财务");
        }
        if (key.contains("行政")) {
            return repository.findEmployeeByKeyword("周行政");
        }
        return repository.findEmployeeByKeyword(key);
    }

    public String formatResolve(String raw) {
        return resolve(raw)
                .map(e -> "解析成功：" + e.name() + " / " + e.title() + " / " + e.deptName()
                        + " / email=" + e.email() + " / feishu=" + e.feishuOpenId()
                        + " / empNo=" + e.empNo())
                .orElse("未能解析联系人「" + raw + "」，请改用姓名、工号或邮箱。可先调用 listDepartmentMembers 查看组织架构。");
    }

    public String listDepartment(String deptName) {
        List<Employee> list = repository.listByDeptName(deptName == null ? "" : deptName);
        if (list.isEmpty()) {
            list = repository.listEmployees();
        }
        return list.stream()
                .map(e -> "- " + e.empNo() + " " + e.name() + " | " + e.title()
                        + " | " + e.deptName() + " | " + e.email())
                .collect(Collectors.joining("\n", "【通讯录】共 " + list.size() + " 人\n", ""));
    }
}
