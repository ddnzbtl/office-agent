package com.example.officeagent.service;

/**
 * PPT 皮肤模板。
 */
public enum PptTheme {
    CORPORATE("#0f766e", "#134e4a", "商务青绿"),
    OCEAN("#2563eb", "#1e3a8a", "深蓝海洋"),
    SUNSET("#c2410c", "#9a3412", "暖橙述职"),
    MINIMAL("#334155", "#0f172a", "极简灰");

    private final String accent;
    private final String dark;
    private final String label;

    PptTheme(String accent, String dark, String label) {
        this.accent = accent;
        this.dark = dark;
        this.label = label;
    }

    public String getAccent() { return accent; }
    public String getDark() { return dark; }
    public String getLabel() { return label; }

    public static PptTheme from(String raw) {
        if (raw == null || raw.isBlank()) {
            return CORPORATE;
        }
        try {
            return PptTheme.valueOf(raw.trim().toUpperCase());
        } catch (Exception e) {
            return CORPORATE;
        }
    }
}
