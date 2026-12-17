package com.example.officeagent.domain;

/**
 * 邮件附件（内存字节，发送时写入 MimeMessage）。
 */
public class MailAttachment {

    private final String fileName;
    private final String contentType;
    private final byte[] content;

    public MailAttachment(String fileName, String contentType, byte[] content) {
        this.fileName = fileName;
        this.contentType = contentType == null || contentType.isBlank()
                ? "application/octet-stream" : contentType;
        this.content = content == null ? new byte[0] : content;
    }

    public String getFileName() { return fileName; }
    public String getContentType() { return contentType; }
    public byte[] getContent() { return content; }
}
