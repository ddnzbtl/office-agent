package com.example.officeagent.domain;

/**
 * 人员新建/更新请求体。
 */
public class EmployeeUpsertRequest {

    private String empNo;
    private String name;
    private String title;
    private Long deptId;
    private String email;
    private String feishuOpenId;
    private String phone;
    private String roleCode;
    private String status;

    public String getEmpNo() { return empNo; }
    public void setEmpNo(String empNo) { this.empNo = empNo; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public Long getDeptId() { return deptId; }
    public void setDeptId(Long deptId) { this.deptId = deptId; }
    public String getEmail() { return email; }
    public void setEmail(String email) { this.email = email; }
    public String getFeishuOpenId() { return feishuOpenId; }
    public void setFeishuOpenId(String feishuOpenId) { this.feishuOpenId = feishuOpenId; }
    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }
    public String getRoleCode() { return roleCode; }
    public void setRoleCode(String roleCode) { this.roleCode = roleCode; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}
