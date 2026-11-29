package vn.aiot.biochar.common.util;

import java.util.List;
import java.util.Locale;
import vn.aiot.biochar.common.exception.AppException;

/**
 * Kiểm tra hardware và phiên bản firmware trước khi tạo đợt OTA.
 */
public final class FirmwareCompatibility {

    private FirmwareCompatibility() {
    }

    /** Hardware khớp khi bằng nhau hoặc là biến thể "<model> + ..." của model được chấp nhận. */
    public static boolean isCompatible(String hardware, List<String> accepted) {
        if (hardware == null || accepted == null) {
            return false;
        }
        String actual = hardware.trim().toLowerCase(Locale.ROOT);
        return accepted.stream().filter(value -> value != null)
                .map(value -> value.trim().toLowerCase(Locale.ROOT))
                .anyMatch(value -> actual.equals(value) || actual.startsWith(value + " +"));
    }

    public static boolean validVersion(String version) {
        return version != null && version.matches("^\\d+(\\.\\d+){0,3}$");
    }

    public static int compareVersions(String current, String minimum) {
        if (!validVersion(current)) {
            throw AppException.conflict("Phiên bản firmware hiện tại không hợp lệ.");
        }
        String[] left = current.split("\\.");
        String[] right = minimum.split("\\.");
        for (int index = 0; index < Math.max(left.length, right.length); index++) {
            int currentPart = index < left.length ? Integer.parseInt(left[index]) : 0;
            int minimumPart = index < right.length ? Integer.parseInt(right[index]) : 0;
            if (currentPart != minimumPart) {
                return Integer.compare(currentPart, minimumPart);
            }
        }
        return 0;
    }
}
