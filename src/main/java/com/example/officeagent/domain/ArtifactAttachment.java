package com.example.officeagent.domain;

/**
 * 本轮生成的可下载附件（PPT / 图片），供前端预览与下载。
 */
public class ArtifactAttachment {

    private String artifactNo;
    private String title;
    private String kind;
    private String url;
    private String mimeType;
    private String fileName;

    public ArtifactAttachment() {
    }

    public ArtifactAttachment(String artifactNo, String title, String kind,
                              String url, String mimeType, String fileName) {
        this.artifactNo = artifactNo;
        this.title = title;
        this.kind = kind;
        this.url = url;
        this.mimeType = mimeType;
        this.fileName = fileName;
    }

    public String getArtifactNo() { return artifactNo; }
    public void setArtifactNo(String artifactNo) { this.artifactNo = artifactNo; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public String getMimeType() { return mimeType; }
    public void setMimeType(String mimeType) { this.mimeType = mimeType; }
    public String getFileName() { return fileName; }
    public void setFileName(String fileName) { this.fileName = fileName; }
}
