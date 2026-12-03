package vn.aiot.biochar.dto.request;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Báo cáo tiến độ do gateway agent gửi (sha256 là checksum gateway tự tính trên file đã tải). */
public record DeploymentProgressRequest(
        @NotBlank String status,
        @JsonProperty("progress_pct") @DecimalMin("0.0") @DecimalMax("100.0") BigDecimal progressPct,
        @JsonProperty("integrity_ok") Boolean integrityOk,
        @JsonProperty("compatibility_ok") Boolean compatibilityOk,
        String message,
        @Size(max = 64) String sha256) {
}
