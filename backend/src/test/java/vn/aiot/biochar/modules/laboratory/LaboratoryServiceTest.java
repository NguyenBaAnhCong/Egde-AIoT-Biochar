package vn.aiot.biochar.modules.laboratory;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.JdbcLaboratoryDao;
import vn.aiot.biochar.dto.ImportResult;
import vn.aiot.biochar.modules.auth.AppUser;

class LaboratoryServiceTest {

    private final LaboratoryService service = new LaboratoryService(new JdbcLaboratoryDao(null, null));
    private final AppUser actor = new AppUser(
            UUID.randomUUID(), "lab-user", "lab@example.com", "Lab User", true, null, List.of(), List.of());

    @Test
    void requiresMethodFieldsBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("methods", actor, Map.of(
                        "parameter_code", "PH",
                        "name", "Phương pháp đo pH",
                        "unit", "pH")));

        assertEquals(400, exception.status());
        assertEquals("method_code", exception.details().getFirst().field());
    }

    @Test
    void rejectsNegativeDetectionLimitBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.create("methods", actor, Map.of(
                        "method_code", "PH-01",
                        "parameter_code", "PH",
                        "name", "Phương pháp đo pH",
                        "unit", "pH",
                        "detection_limit", -1)));

        assertEquals(400, exception.status());
        assertEquals("detection_limit", exception.details().getFirst().field());
    }

    @Test
    void rejectsMalformedSensorComparisonDateBeforeDatabaseAccess() {
        AppException exception = assertThrows(
                AppException.class,
                () -> service.sensorVsLab(Map.of("from", "2026-99-99")));

        assertEquals(400, exception.status());
        assertEquals("from", exception.details().getFirst().field());
    }

    @Test
    void reportsMissingExcelHeaderInsteadOfFailingOnNullRow() throws Exception {
        String encoded;
        try (XSSFWorkbook workbook = new XSSFWorkbook();
                ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            workbook.createSheet("KetQua").createRow(1).createCell(0).setCellValue("sample-code");
            workbook.write(output);
            encoded = Base64.getEncoder().encodeToString(output.toByteArray());
        }

        ImportResult result = service.importResults(actor, encoded, true);

        assertEquals(1, result.errors().size());
        assertEquals("header", result.errors().getFirst().field());
    }
}
