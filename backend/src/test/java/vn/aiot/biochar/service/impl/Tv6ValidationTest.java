package vn.aiot.biochar.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dto.request.ModelRequest;
import vn.aiot.biochar.dto.request.ModelVersionRequest;
import vn.aiot.biochar.dto.request.OtaPackageRequest;

class Tv6ValidationTest {

    @Test
    void rejectsUnsupportedModelTaskTypeBeforeDatabaseAccess() {
        ModelServiceImpl service = new ModelServiceImpl(null, null, null, null);

        AppException exception = assertThrows(AppException.class, () -> service.create(
                new ModelRequest("MODEL-X", "Test model", "UNSUPPORTED", "SOIL_HEALTH", null, null), null));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsMalformedArtifactChecksumBeforeDatabaseAccess() {
        ModelServiceImpl service = new ModelServiceImpl(null, null, null, null);

        AppException exception = assertThrows(AppException.class, () -> service.createVersion(
                UUID.randomUUID(),
                new ModelVersionRequest("1.0.0", null, "TFLITE", "INT8", "https://example.invalid/model.tflite",
                        "not-a-sha256", null, null, null, null, null, null),
                null));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsMalformedOtaChecksumBeforeDatabaseAccess() {
        OtaPackageServiceImpl service = new OtaPackageServiceImpl(null, null, null);

        AppException exception = assertThrows(AppException.class, () -> service.create(
                new OtaPackageRequest("PKG-X", "FIRMWARE", null, "1.0.0", "https://example.invalid/firmware.bin",
                        "bad", null, 10, List.of("ESP32"), null, null),
                null));

        assertEquals(400, exception.status());
    }
}
