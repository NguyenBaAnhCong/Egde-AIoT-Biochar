package vn.aiot.biochar.common.util;

import java.util.Locale;

/**
 * Chuẩn hoá chuỗi đầu vào dùng chung cho các service TV6.
 */
public final class Tv6Text {

    private Tv6Text() {
    }

    public static String upper(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    public static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public static String lower(String value) {
        return value == null ? null : value.trim().toLowerCase(Locale.ROOT);
    }
}
