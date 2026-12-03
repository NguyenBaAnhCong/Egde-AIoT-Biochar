package vn.aiot.biochar.modules.tv5;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.CellStyle;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.IndexedColors;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.pdmodel.font.PDFont;
import org.apache.pdfbox.pdmodel.font.PDType0Font;
import org.apache.pdfbox.util.Matrix;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.ITv5ReportDao;
import vn.aiot.biochar.dto.request.Tv5ReportRequest;
import vn.aiot.biochar.dto.response.Tv5ReportCreated;

@Service
public class Tv5ReportService {

    private static final Logger LOGGER = LoggerFactory.getLogger(Tv5ReportService.class);
    private static final Map<String, String> TITLES = Map.of(
            "TECHNICAL", "Báo cáo kỹ thuật",
            "ECONOMIC", "Báo cáo kinh tế",
            "ENVIRONMENTAL", "Báo cáo môi trường");
    private static final Map<String, List<Column>> COLUMNS = Map.of(
            "TECHNICAL", List.of(
                    new Column("treatment_code", "Nghiệm thức"),
                    new Column("plot_code", "Ô đất"),
                    new Column("version_code", "Phiên bản SQI"),
                    new Column("n_days", "Số ngày có điểm"),
                    new Column("mean_sqi", "SQI trung bình"),
                    new Column("mean_coverage", "Độ phủ TB (%)")),
            "ECONOMIC", List.of(
                    new Column("treatment_code", "Nghiệm thức"),
                    new Column("plot_code", "Ô đất"),
                    new Column("yield_t_ha", "Năng suất (t/ha)"),
                    new Column("revenue_vnd_ha", "Doanh thu (đ/ha)"),
                    new Column("total_cost_vnd_ha", "Chi phí (đ/ha)"),
                    new Column("profit_vnd_ha", "Lợi nhuận (đ/ha)"),
                    new Column("bcr", "BCR")),
            "ENVIRONMENTAL", List.of(
                    new Column("treatment_code", "Nghiệm thức"),
                    new Column("plot_code", "Ô đất"),
                    new Column("carbon_sequestered_kg_ha", "Carbon lưu giữ (kg/ha)")));
    private static final Map<String, String> MIME_TYPES = Map.of(
            "PDF", "application/pdf",
            "XLSX", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");

    private final ITv5ReportDao tv5Dao;
    private final UserTransactionService transactions;
    private final JsonMapper jsonMapper;
    private final Path reportDirectory;
    private final Path pdfFontPath;

    public Tv5ReportService(
            ITv5ReportDao tv5Dao,
            UserTransactionService transactions,
            JsonMapper jsonMapper,
            @Value("${tv5.report-dir:./.tv5-reports}") String reportDirectory,
            @Value("${tv5.pdf-font:}") String pdfFont) {
        this.tv5Dao = tv5Dao;
        this.transactions = transactions;
        this.jsonMapper = jsonMapper;
        this.reportDirectory = Path.of(reportDirectory).toAbsolutePath().normalize();
        this.pdfFontPath = findFont(pdfFont);
    }

    public record PageResult(List<Map<String, Object>> rows, int page, int limit, long total) {
    }

    public Map<String, Object> options() {
        return tv5Dao.reportOptions();
    }

    public PageResult reports(Map<String, String> filters) {
        int page = parseInteger(filters.get("page"), 1, "page");
        int limit = parseInteger(filters.get("limit"), 20, "limit");
        if (page < 1 || page > 1_000_000 || limit < 1 || limit > 100) {
            throw AppException.badRequest("Phân trang yêu cầu page ≥ 1 và limit từ 1 đến 100.");
        }
        Long total = tv5Dao.countReports();
        return new PageResult(tv5Dao.reports(limit, (long) (page - 1) * limit),
                page, limit, total == null ? 0 : total);
    }

    public List<Map<String, Object>> kpis() {
        return tv5Dao.reportKpis();
    }

    public Tv5ReportCreated create(UUID actorId, Tv5ReportRequest body) {
        String type = requiredText(body.type(), "type").toUpperCase(Locale.ROOT);
        String format = requiredText(body.format(), "format").toUpperCase(Locale.ROOT);
        if (!TITLES.containsKey(type) || !MIME_TYPES.containsKey(format)) {
            throw AppException.badRequest("Loại hoặc định dạng báo cáo không được hỗ trợ.");
        }
        UUID experimentId = requiredUuid(body.experiment(), "experiment");
        UUID treatmentId = optionalUuid(body.treatment(), "treatment");
        UUID seasonId = optionalUuid(body.season(), "season");
        LocalDate from = optionalDate(body.from(), "from");
        LocalDate to = optionalDate(body.to(), "to");
        if (from != null && to != null && from.isAfter(to)) {
            throw AppException.badRequest("Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.");
        }
        if (!"TECHNICAL".equals(type) && (from != null || to != null)) {
            throw AppException.badRequest("Bộ lọc ngày chỉ áp dụng cho báo cáo kỹ thuật.");
        }

        Map<String, Object> scope = tv5Dao.reportScope(experimentId, treatmentId, seasonId);
        if (scope.isEmpty()
                || treatmentId != null && scope.get("treatment_code") == null
                || seasonId != null && scope.get("season_code") == null) {
            throw AppException.badRequest("Thí nghiệm, nghiệm thức hoặc mùa vụ không thuộc phạm vi đã chọn.");
        }
        List<Map<String, Object>> rows =
                tv5Dao.reportRows(type, experimentId, treatmentId, seasonId, from, to);
        if (rows.isEmpty()) {
            throw new AppException(422, "NO_REPORT_DATA",
                    "Không có dữ liệu cho bộ lọc đã chọn. Hãy thử chọn tất cả nghiệm thức hoặc mùa vụ.");
        }

        Map<String, Object> parameters = new LinkedHashMap<>();
        parameters.put("experiment", experimentId);
        parameters.put("treatment", treatmentId);
        parameters.put("season", seasonId);
        parameters.put("from", from);
        parameters.put("to", to);
        String parametersJson = writeJson(parameters);
        String description = reportDescription(scope, from, to);
        UUID reportId = transactions.execute(actorId, "Tạo báo cáo TV5", () -> tv5Dao.createReport(
                type, TITLES.get(type), experimentId, seasonId, from, to, parametersJson, format, actorId));
        Path output = reportPath(reportId, format);
        try {
            Files.createDirectories(reportDirectory);
            byte[] content = "PDF".equals(format)
                    ? createPdf(TITLES.get(type), description, COLUMNS.get(type), rows)
                    : createSpreadsheet(TITLES.get(type), description, COLUMNS.get(type), rows);
            Files.write(output, content);
            transactions.execute(actorId, "Lưu tệp báo cáo TV5", () -> tv5Dao.updateReportStatus(
                    reportId, "READY", "/api/v1/tv5/reports/" + reportId + "/file", null));
            return new Tv5ReportCreated(reportId, "READY");
        } catch (IOException | RuntimeException exception) {
            LOGGER.error("TV5 report generation failed for {}", reportId, exception);
            try {
                Files.deleteIfExists(output);
                transactions.execute(actorId, "Ghi nhận lỗi báo cáo TV5", () -> tv5Dao.updateReportStatus(
                        reportId, "FAILED", null, "Không tạo được tệp báo cáo. Xem log máy chủ."));
            } catch (IOException | RuntimeException persistenceFailure) {
                exception.addSuppressed(persistenceFailure);
                LOGGER.error("TV5 report failure state could not be persisted for {}", reportId, persistenceFailure);
            }
            throw new IllegalStateException("Không tạo được tệp báo cáo TV5.", exception);
        }
    }

    public Download download(UUID reportId) {
        Map<String, Object> report = tv5Dao.reportFile(reportId);
        if (report.isEmpty()) {
            throw AppException.notFound("Báo cáo chưa sẵn sàng hoặc không còn tồn tại.");
        }
        String format = String.valueOf(report.get("file_format"));
        String mimeType = MIME_TYPES.get(format);
        if (mimeType == null) {
            throw AppException.notFound("Định dạng tệp báo cáo không được hỗ trợ.");
        }
        Path path = reportPath(reportId, format);
        try {
            return new Download(Files.readAllBytes(path), reportId + "." + format.toLowerCase(Locale.ROOT), mimeType);
        } catch (IOException exception) {
            LOGGER.error("TV5 report file could not be read for {}", reportId, exception);
            throw AppException.notFound("Tệp báo cáo không còn trên máy chủ.");
        }
    }

    private Path reportPath(UUID reportId, String format) {
        String extension = format.equals("PDF") ? ".pdf" : ".xlsx";
        Path path = reportDirectory.resolve(reportId + extension).normalize();
        if (!path.startsWith(reportDirectory)) {
            throw new IllegalArgumentException("Invalid report path");
        }
        return path;
    }

    private byte[] createSpreadsheet(
            String title, String scope, List<Column> columns, List<Map<String, Object>> rows) throws IOException {
        try (XSSFWorkbook workbook = new XSSFWorkbook(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Báo cáo");
            sheet.createFreezePane(0, 4);
            CellStyle titleStyle = workbook.createCellStyle();
            var titleFont = workbook.createFont();
            titleFont.setBold(true);
            titleFont.setFontHeightInPoints((short) 16);
            titleStyle.setFont(titleFont);
            Row titleRow = sheet.createRow(0);
            titleRow.createCell(0).setCellValue(title);
            titleRow.getCell(0).setCellStyle(titleStyle);
            sheet.createRow(1).createCell(0).setCellValue(scope);

            CellStyle headerStyle = workbook.createCellStyle();
            headerStyle.setFillForegroundColor(IndexedColors.DARK_GREEN.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            headerStyle.setBorderBottom(BorderStyle.THIN);
            var headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerFont.setColor(IndexedColors.WHITE.getIndex());
            headerStyle.setFont(headerFont);

            Row header = sheet.createRow(3);
            for (int i = 0; i < columns.size(); i++) {
                Cell cell = header.createCell(i);
                cell.setCellValue(columns.get(i).title());
                cell.setCellStyle(headerStyle);
            }
            int rowIndex = 4;
            for (Map<String, Object> data : rows) {
                Row row = sheet.createRow(rowIndex++);
                for (int i = 0; i < columns.size(); i++) {
                    Object value = data.get(columns.get(i).key());
                    Cell cell = row.createCell(i);
                    if (value instanceof Number number) {
                        cell.setCellValue(number.doubleValue());
                    } else if (value != null) {
                        cell.setCellValue(String.valueOf(value));
                    }
                }
            }
            if (!rows.isEmpty()) {
                sheet.setAutoFilter(new org.apache.poi.ss.util.CellRangeAddress(
                        3, 3 + rows.size(), 0, columns.size() - 1));
            } else {
                sheet.createRow(rowIndex).createCell(0).setCellValue("Không có dữ liệu cho bộ lọc này.");
            }
            for (int i = 0; i < columns.size(); i++) {
                sheet.setColumnWidth(i, Math.min(12000, Math.max(3000, columns.get(i).title().length() * 320)));
            }
            workbook.write(output);
            return output.toByteArray();
        }
    }

    private byte[] createPdf(String title, String scope, List<Column> columns, List<Map<String, Object>> rows)
            throws IOException {
        if (pdfFontPath == null) {
            throw new IOException("No Unicode PDF font is available. Configure TV5_PDF_FONT.");
        }
        try (PDDocument document = new PDDocument(); ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            PDFont font = PDType0Font.load(document, pdfFontPath.toFile());
            PDRectangle pageSize = new PDRectangle(PDRectangle.A4.getHeight(), PDRectangle.A4.getWidth());
            PDPage page = new PDPage(pageSize);
            document.addPage(page);
            float margin = 36;
            float fontSize = 8;
            float columnWidth = (pageSize.getWidth() - 2 * margin) / columns.size();
            float y = pageSize.getHeight() - margin;
            PDPageContentStream stream = new PDPageContentStream(document, page);
            try {
                y = drawPdfText(stream, font, 17, title, margin, y);
                y = drawPdfText(stream, font, 9, scope, margin, y - 5);
                y -= 18;
                y = drawPdfRow(stream, font, columns.stream().map(Column::title).toList(),
                        margin, y, columnWidth, fontSize, true);
                for (Map<String, Object> row : rows) {
                    List<String> values = new ArrayList<>();
                    for (Column column : columns) {
                        values.add(display(row.get(column.key())));
                    }
                    if (y - pdfRowHeight(values, font, fontSize, columnWidth) < margin) {
                        stream.close();
                        page = new PDPage(pageSize);
                        document.addPage(page);
                        stream = new PDPageContentStream(document, page);
                        y = pageSize.getHeight() - margin;
                        y = drawPdfRow(stream, font, columns.stream().map(Column::title).toList(),
                                margin, y, columnWidth, fontSize, true);
                    }
                    y = drawPdfRow(stream, font, values, margin, y, columnWidth, fontSize, false);
                }
                if (rows.isEmpty()) {
                    drawPdfText(stream, font, 10, "Không có dữ liệu cho bộ lọc này.", margin, y - 8);
                }
            } finally {
                stream.close();
            }
            document.save(output);
            return output.toByteArray();
        }
    }

    private float drawPdfRow(
            PDPageContentStream stream, PDFont font, List<String> values, float x, float y,
            float columnWidth, float fontSize, boolean header) throws IOException {
        List<List<String>> wrapped = new ArrayList<>();
        for (String value : values) {
            List<String> pieces = wrap(value, font, fontSize, columnWidth - 8);
            wrapped.add(pieces);
        }
        float height = pdfRowHeight(values, font, fontSize, columnWidth);
        if (header) {
            stream.setNonStrokingColor(225 / 255f, 239 / 255f, 229 / 255f);
            stream.addRect(x, y - height, columnWidth * values.size(), height);
            stream.fill();
        }
        stream.setStrokingColor(219 / 255f, 229 / 255f, 220 / 255f);
        stream.moveTo(x, y - height);
        stream.lineTo(x + columnWidth * values.size(), y - height);
        stream.stroke();
        for (int i = 0; i < wrapped.size(); i++) {
            List<String> cell = wrapped.get(i);
            for (int line = 0; line < cell.size(); line++) {
                float textY = y - 12 - line * (fontSize + 3);
                stream.beginText();
                stream.setFont(font, fontSize);
                stream.setNonStrokingColor(34 / 255f, 53 / 255f, 43 / 255f);
                stream.setTextMatrix(Matrix.getTranslateInstance(x + i * columnWidth + 4, textY));
                stream.showText(pdfSafe(cell.get(line), font));
                stream.endText();
            }
        }
        return y - height;
    }

    private static float pdfRowHeight(List<String> values, PDFont font, float fontSize, float columnWidth)
            throws IOException {
        int lines = 1;
        for (String value : values) {
            lines = Math.max(lines, wrap(value, font, fontSize, columnWidth - 8).size());
        }
        return lines * (fontSize + 3) + 8;
    }

    private float drawPdfText(PDPageContentStream stream, PDFont font, float size, String text, float x, float y)
            throws IOException {
        List<String> lines = wrap(text, font, size, PDRectangle.A4.getHeight() - 72);
        for (String line : lines) {
            stream.beginText();
            stream.setFont(font, size);
            stream.setNonStrokingColor(34 / 255f, 53 / 255f, 43 / 255f);
            stream.setTextMatrix(Matrix.getTranslateInstance(x, y));
            stream.showText(pdfSafe(line, font));
            stream.endText();
            y -= size + 4;
        }
        return y;
    }

    private static List<String> wrap(String value, PDFont font, float size, float width) throws IOException {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : value.split("\\s+")) {
            String candidate = line.isEmpty() ? word : line + " " + word;
            if (!line.isEmpty() && font.getStringWidth(pdfSafe(candidate, font)) * size / 1000 > width) {
                lines.add(line.toString());
                line.setLength(0);
                line.append(word);
            } else {
                line.setLength(0);
                line.append(candidate);
            }
        }
        if (!line.isEmpty()) {
            lines.add(line.toString());
        }
        return lines.isEmpty() ? List.of("") : lines;
    }

    private static String pdfSafe(String value, PDFont font) throws IOException {
        StringBuilder result = new StringBuilder();
        for (int offset = 0; offset < value.length();) {
            int codePoint = value.codePointAt(offset);
            String character = new String(Character.toChars(codePoint));
            try {
                font.encode(character);
                result.append(character);
            } catch (IllegalArgumentException exception) {
                result.append('?');
            }
            offset += Character.charCount(codePoint);
        }
        return result.toString();
    }

    private static String display(Object value) {
        if (value == null) {
            return "—";
        }
        if (value instanceof Number number) {
            return String.format(Locale.forLanguageTag("vi-VN"), "%,.4f", number.doubleValue());
        }
        return String.valueOf(value);
    }

    private Path findFont(String configured) {
        if (configured != null && !configured.isBlank()) {
            Path path = Path.of(configured).toAbsolutePath().normalize();
            if (Files.isRegularFile(path)) {
                return path;
            }
            throw new IllegalStateException("Configured TV5 PDF font does not exist: " + path);
        }
        for (Path candidate : List.of(
                Path.of(System.getenv().getOrDefault("WINDIR", "C:\\Windows"), "Fonts", "arial.ttf"),
                Path.of("/usr/share/fonts/truetype/dejavu/DejaVuSans.ttf"),
                Path.of("/usr/share/fonts/dejavu/DejaVuSans.ttf"),
                Path.of("/usr/share/fonts/TTF/DejaVuSans.ttf"),
                Path.of("/usr/share/fonts/truetype/liberation2/LiberationSans-Regular.ttf"))) {
            if (Files.isRegularFile(candidate)) {
                return candidate;
            }
        }
        return null;
    }

    private static String reportDescription(Map<String, Object> scope, LocalDate from, LocalDate to) {
        List<String> parts = new ArrayList<>();
        parts.add("Thí nghiệm " + scope.get("experiment_code"));
        if (scope.get("treatment_code") != null) {
            parts.add("Nghiệm thức " + scope.get("treatment_code"));
        }
        if (scope.get("season_code") != null) {
            parts.add("Mùa vụ " + scope.get("season_code"));
        }
        if (from != null) {
            parts.add("Từ " + from);
        }
        if (to != null) {
            parts.add("Đến " + to);
        }
        return String.join(" · ", parts);
    }

    private String writeJson(Object value) {
        try {
            return jsonMapper.writeValueAsString(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Không thể tuần tự hóa bộ lọc báo cáo.", exception);
        }
    }

    private static String requiredText(Object value, String field) {
        if (!(value instanceof String text) || text.isBlank() || text.length() > 64) {
            throw AppException.badRequest(field + " không hợp lệ.");
        }
        return text.trim();
    }

    private static UUID requiredUuid(Object value, String field) {
        UUID result = optionalUuid(value, field);
        if (result == null) {
            throw AppException.badRequest("Cần chọn " + field + " hợp lệ.");
        }
        return result;
    }

    private static UUID optionalUuid(Object value, String field) {
        if (value == null || value instanceof String text && text.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(String.valueOf(value));
        } catch (IllegalArgumentException exception) {
            throw AppException.badRequest(field + " không hợp lệ.");
        }
    }

    private static LocalDate optionalDate(Object value, String field) {
        if (value == null || value instanceof String text && text.isBlank()) {
            return null;
        }
        if (!(value instanceof String text)) {
            throw AppException.badRequest(field + " phải theo định dạng YYYY-MM-DD.");
        }
        try {
            return LocalDate.parse(text);
        } catch (DateTimeParseException exception) {
            throw AppException.badRequest(field + " phải theo định dạng YYYY-MM-DD.");
        }
    }

    private static int parseInteger(String value, int fallback, String field) {
        if (value == null || value.isBlank()) {
            return fallback;
        }
        try {
            return Integer.parseInt(value);
        } catch (NumberFormatException exception) {
            throw AppException.badRequest(field + " phải là số nguyên.");
        }
    }

    public record Download(byte[] content, String filename, String contentType) {
    }

    private record Column(String key, String title) {
    }
}
