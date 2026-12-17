package com.example.officeagent.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "office-agent")
public class OfficeAgentProperties {

    /**
     * 单轮允许的工具调用步数软上限（课件第四章 §4.1 / §4.3）。
     * <p>Spring AI 循环本身也可能有限制；业务层用该值提示「接近上限请拆轮」，
     * 防止模型在同一轮里死循环调同一 Tool。
     */
    private int maxToolSteps = 10;
    private int requestTimeoutSeconds = 90;
    /** 写操作（发消息/邮件）是否要求 confirm=true，贴近生产二次确认 */
    private boolean writeConfirmRequired = true;
    private final Security security = new Security();
    private final Feishu feishu = new Feishu();
    private final Mail mail = new Mail();
    private final Seed seed = new Seed();
    private final Audit audit = new Audit();
    private final Knowledge knowledge = new Knowledge();
    private final Milvus milvus = new Milvus();
    private final Artifact artifact = new Artifact();
    private final Image image = new Image();
    private final Vision vision = new Vision();

    public int getMaxToolSteps() {
        return maxToolSteps;
    }

    public void setMaxToolSteps(int maxToolSteps) {
        this.maxToolSteps = maxToolSteps;
    }

    public int getRequestTimeoutSeconds() {
        return requestTimeoutSeconds;
    }

    public void setRequestTimeoutSeconds(int requestTimeoutSeconds) {
        this.requestTimeoutSeconds = requestTimeoutSeconds;
    }

    public boolean isWriteConfirmRequired() {
        return writeConfirmRequired;
    }

    public void setWriteConfirmRequired(boolean writeConfirmRequired) {
        this.writeConfirmRequired = writeConfirmRequired;
    }

    public Security getSecurity() {
        return security;
    }

    public Feishu getFeishu() {
        return feishu;
    }

    public Mail getMail() {
        return mail;
    }

    public Seed getSeed() {
        return seed;
    }

    public Audit getAudit() {
        return audit;
    }

    public Knowledge getKnowledge() {
        return knowledge;
    }

    public Milvus getMilvus() {
        return milvus;
    }

    public Artifact getArtifact() {
        return artifact;
    }

    public Image getImage() {
        return image;
    }

    public Vision getVision() {
        return vision;
    }

    public static class Security {
        private boolean enabled = true;
        private String adminUsername = "admin";
        private String adminPassword = "change-me-admin";
        private String userUsername = "demo";
        private String userPassword = "change-me-user";

        public boolean isEnabled() { return enabled; }
        public void setEnabled(boolean enabled) { this.enabled = enabled; }
        public String getAdminUsername() { return adminUsername; }
        public void setAdminUsername(String adminUsername) { this.adminUsername = adminUsername; }
        public String getAdminPassword() { return adminPassword; }
        public void setAdminPassword(String adminPassword) { this.adminPassword = adminPassword; }
        public String getUserUsername() { return userUsername; }
        public void setUserUsername(String userUsername) { this.userUsername = userUsername; }
        public String getUserPassword() { return userPassword; }
        public void setUserPassword(String userPassword) { this.userPassword = userPassword; }
    }

    public static class Feishu {
        /** true=Mock；false 且配置了 appId/secret 则走开放平台 */
        private boolean mockEnabled = true;
        private String appId = "";
        private String appSecret = "";
        private String apiBase = "https://open.feishu.cn";
        /** 默认日历 ID，空则仅本地库创建日程 */
        private String calendarId = "";

        public boolean isMockEnabled() { return mockEnabled; }
        public void setMockEnabled(boolean mockEnabled) { this.mockEnabled = mockEnabled; }
        public String getAppId() { return appId; }
        public void setAppId(String appId) { this.appId = appId; }
        public String getAppSecret() { return appSecret; }
        public void setAppSecret(String appSecret) { this.appSecret = appSecret; }
        public String getApiBase() { return apiBase; }
        public void setApiBase(String apiBase) { this.apiBase = apiBase; }
        public String getCalendarId() { return calendarId; }
        public void setCalendarId(String calendarId) { this.calendarId = calendarId; }

        public boolean isRealApiReady() {
            return !mockEnabled
                    && appId != null && !appId.isBlank()
                    && appSecret != null && !appSecret.isBlank();
        }
    }

    public static class Mail {
        private boolean mockEnabled = true;
        /** 默认 QQ 邮箱 SMTP */
        private String host = "smtp.qq.com";
        /** QQ 推荐 465（SSL）；也可用 587（STARTTLS） */
        private int port = 465;
        private String username = "";
        /** QQ 邮箱「授权码」，不是登录密码 */
        private String password = "";
        private String from = "";
        private boolean tls = true;
        /** port=465 时建议 true */
        private boolean ssl = true;

        public boolean isMockEnabled() { return mockEnabled; }
        public void setMockEnabled(boolean mockEnabled) { this.mockEnabled = mockEnabled; }
        public String getHost() { return host; }
        public void setHost(String host) { this.host = host; }
        public int getPort() { return port; }
        public void setPort(int port) { this.port = port; }
        public String getUsername() { return username; }
        public void setUsername(String username) { this.username = username; }
        public String getPassword() { return password; }
        public void setPassword(String password) { this.password = password; }
        public String getFrom() { return from; }
        public void setFrom(String from) { this.from = from; }
        public boolean isTls() { return tls; }
        public void setTls(boolean tls) { this.tls = tls; }
        public boolean isSsl() { return ssl; }
        public void setSsl(boolean ssl) { this.ssl = ssl; }
    }

    public static class Seed {
        private int salesMonths = 12;
        private int ordersPerMonth = 60;
        public int getSalesMonths() { return salesMonths; }
        public void setSalesMonths(int salesMonths) { this.salesMonths = salesMonths; }
        public int getOrdersPerMonth() { return ordersPerMonth; }
        public void setOrdersPerMonth(int ordersPerMonth) { this.ordersPerMonth = ordersPerMonth; }
    }

    public static class Audit {
        private boolean persistSteps = true;
        /** 落库前脱敏手机号/邮箱/身份证/API Key */
        private boolean maskPii = true;

        public boolean isPersistSteps() { return persistSteps; }
        public void setPersistSteps(boolean persistSteps) { this.persistSteps = persistSteps; }
        public boolean isMaskPii() { return maskPii; }
        public void setMaskPii(boolean maskPii) { this.maskPii = maskPii; }
    }

    public static class Knowledge {
        /** memory | milvus */
        private String mode = "memory";
        private int topK = 4;
        private double minScore = 0.35;
        /** 上传知识库落盘目录 */
        private String uploadDir = "./data/knowledge";

        public String getMode() { return mode; }
        public void setMode(String mode) { this.mode = mode; }
        public int getTopK() { return topK; }
        public void setTopK(int topK) { this.topK = topK; }
        public double getMinScore() { return minScore; }
        public void setMinScore(double minScore) { this.minScore = minScore; }
        public String getUploadDir() { return uploadDir; }
        public void setUploadDir(String uploadDir) { this.uploadDir = uploadDir; }

        public boolean isMilvus() {
            return "milvus".equalsIgnoreCase(mode);
        }
    }

    public static class Milvus {
        private String host = "localhost";
        private int port = 19530;
        private String collection = "office_agent_docs";
        private int vectorDim = 1024;

        public String getHost() { return host; }
        public void setHost(String host) { this.host = host; }
        public int getPort() { return port; }
        public void setPort(int port) { this.port = port; }
        public String getCollection() { return collection; }
        public void setCollection(String collection) { this.collection = collection; }
        public int getVectorDim() { return vectorDim; }
        public void setVectorDim(int vectorDim) { this.vectorDim = vectorDim; }
    }

    public static class Artifact {
        private String dir = "./data/artifacts";

        public String getDir() { return dir; }
        public void setDir(String dir) { this.dir = dir; }
    }

    public static class Image {
        private String model = "wanx2.1-t2i-turbo";

        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
    }

    public static class Vision {
        /** 通义视觉理解模型 */
        private String model = "qwen-vl-plus";

        public String getModel() { return model; }
        public void setModel(String model) { this.model = model; }
    }
}
