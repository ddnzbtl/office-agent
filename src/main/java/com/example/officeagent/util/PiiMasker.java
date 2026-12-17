package com.example.officeagent.util;

import java.util.regex.Pattern;

/**
 * 审计落库前对常见 PII 做脱敏。
 */
public final class PiiMasker {

    private static final Pattern MOBILE = Pattern.compile("(?<!\\d)(1[3-9]\\d)\\d{4}(\\d{4})(?!\\d)");
    private static final Pattern EMAIL = Pattern.compile("([A-Za-z0-9._%+-]{1,3})[A-Za-z0-9._%+-]*(@[A-Za-z0-9.-]+\\.[A-Za-z]{2,})");
    private static final Pattern ID_CARD = Pattern.compile("(?<!\\d)(\\d{6})\\d{8}(\\d{3}[0-9Xx])(?!\\d)");
    private static final Pattern API_KEY = Pattern.compile("(sk-[A-Za-z0-9]{8})[A-Za-z0-9]+");
    private static final Pattern BANK_CARD = Pattern.compile("(?<!\\d)(\\d{4})\\d{8,11}(\\d{4})(?!\\d)");

    private PiiMasker() {
    }

    public static String mask(String text) {
        if (text == null || text.isEmpty()) {
            return text;
        }
        String r = MOBILE.matcher(text).replaceAll("$1****$2");
        r = EMAIL.matcher(r).replaceAll("$1***$2");
        r = ID_CARD.matcher(r).replaceAll("$1********$2");
        r = API_KEY.matcher(r).replaceAll("$1****");
        r = BANK_CARD.matcher(r).replaceAll("$1********$2");
        return r;
    }
}
