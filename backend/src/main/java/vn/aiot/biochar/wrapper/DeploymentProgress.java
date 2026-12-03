package vn.aiot.biochar.wrapper;

import java.math.BigDecimal;

/**
 * Gói thông tin tiến độ OTA (trạng thái, %, checksum, tương thích) để cập nhật một đợt triển khai.
 */
public record DeploymentProgress(
        String status,
        BigDecimal progressPct,
        Boolean integrityOk,
        Boolean compatibilityOk,
        String message,
        String sha256) {

    public DeploymentProgress(String status, BigDecimal progressPct, Boolean integrityOk,
                              Boolean compatibilityOk, String message) {
        this(status, progressPct, integrityOk, compatibilityOk, message, null);
    }
}
