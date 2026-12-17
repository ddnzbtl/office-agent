package com.example.officeagent.domain;

/**
 * 部门新建/更新请求体。
 */
public class DeptUpsertRequest {

    private String code;
    private String name;
    private Long parentId;
    private String region;

    public String getCode() { return code; }
    public void setCode(String code) { this.code = code; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public Long getParentId() { return parentId; }
    public void setParentId(Long parentId) { this.parentId = parentId; }
    public String getRegion() { return region; }
    public void setRegion(String region) { this.region = region; }
}
