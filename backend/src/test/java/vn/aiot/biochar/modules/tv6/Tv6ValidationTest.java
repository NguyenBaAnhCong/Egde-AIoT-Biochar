package vn.aiot.biochar.modules.tv6;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.Tv6MlDao.ModelInput;
import vn.aiot.biochar.dao.Tv6MlDao.VersionInput;
import vn.aiot.biochar.dao.Tv6OtaDao.PackageInput;

class Tv6ValidationTest {

    @Test
    void rejectsUnsupportedModelTaskTypeBeforeDatabaseAccess() {
        Tv6MlService service = new Tv6MlService(null, null);

        AppException exception = assertThrows(
                AppException.class,
                () -> service.createModel(
                        new ModelInput("MODEL-X", "Test model", "UNSUPPORTED", "SOIL_HEALTH", null, null), null));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsMalformedArtifactChecksumBeforeDatabaseAccess() {
        Tv6MlService service = new Tv6MlService(null, null);

        AppException exception = assertThrows(
                AppException.class,
                () -> service.createVersion(
                        java.util.UUID.randomUUID(),
                        new VersionInput("1.0.0", null, "TFLITE", "INT8",
                                "https://example.invalid/model.tflite", "not-a-sha256", null,
                                null, null, null, null, null),
                        null));

        assertEquals(400, exception.status());
    }

    @Test
    void rejectsMalformedOtaChecksumBeforeDatabaseAccess() {
        Tv6OtaService service = new Tv6OtaService(null, null);

        AppException exception = assertThrows(
                AppException.class,
                () -> service.createPackage(
                        new PackageInput("PKG-X", "FIRMWARE", null, "1.0.0",
                                "https://example.invalid/firmware.bin", "bad", null, 10,
                                List.of("ESP32"), null, null),
                        null));

        assertEquals(400, exception.status());
    }
}
