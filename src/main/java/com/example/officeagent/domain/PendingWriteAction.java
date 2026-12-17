package com.example.officeagent.domain;

/**
 * 写操作待确认（飞书/邮件被 confirm 门拦截时返回前端确认卡）。
 */
public class PendingWriteAction {

    private String channel;
    private String receiver;
    private String subject;
    private String contentPreview;
    private String toolName;
    private String confirmHint;
    /** 附件编号摘要，供确认卡展示与二次调用保留 */
    private String attachmentRef;

    public PendingWriteAction() {
    }

    public PendingWriteAction(String channel, String receiver, String subject,
                              String contentPreview, String toolName, String confirmHint) {
        this(channel, receiver, subject, contentPreview, toolName, confirmHint, null);
    }

    public PendingWriteAction(String channel, String receiver, String subject,
                              String contentPreview, String toolName, String confirmHint,
                              String attachmentRef) {
        this.channel = channel;
        this.receiver = receiver;
        this.subject = subject;
        this.contentPreview = contentPreview;
        this.toolName = toolName;
        this.confirmHint = confirmHint;
        this.attachmentRef = attachmentRef;
    }

    public String getChannel() { return channel; }
    public void setChannel(String channel) { this.channel = channel; }
    public String getReceiver() { return receiver; }
    public void setReceiver(String receiver) { this.receiver = receiver; }
    public String getSubject() { return subject; }
    public void setSubject(String subject) { this.subject = subject; }
    public String getContentPreview() { return contentPreview; }
    public void setContentPreview(String contentPreview) { this.contentPreview = contentPreview; }
    public String getToolName() { return toolName; }
    public void setToolName(String toolName) { this.toolName = toolName; }
    public String getConfirmHint() { return confirmHint; }
    public void setConfirmHint(String confirmHint) { this.confirmHint = confirmHint; }
    public String getAttachmentRef() { return attachmentRef; }
    public void setAttachmentRef(String attachmentRef) { this.attachmentRef = attachmentRef; }
}
