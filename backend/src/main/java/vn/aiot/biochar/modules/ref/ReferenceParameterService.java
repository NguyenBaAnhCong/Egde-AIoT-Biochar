package vn.aiot.biochar.modules.ref;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import vn.aiot.biochar.common.db.UserTransactionService;
import vn.aiot.biochar.common.exception.AppException;
import vn.aiot.biochar.dao.ReferenceParameterDao;
import vn.aiot.biochar.dto.ReferenceParameterView;

@Service
public class ReferenceParameterService {

    public static final List<String> CATEGORIES =
            List.of("SOIL_CHEM", "SOIL_PHYS", "SOIL_BIO", "BIOCHAR", "PLANT", "ENV");
    private final ReferenceParameterDao referenceParameterDao;
    private final UserTransactionService transactions;

    public ReferenceParameterService(ReferenceParameterDao referenceParameterDao, UserTransactionService transactions) {
        this.referenceParameterDao = referenceParameterDao;
        this.transactions = transactions;
    }

    public List<ReferenceParameterView> list(String category) {
        return referenceParameterDao.findAll(category);
    }

    public ReferenceParameterView get(String code) {
        ReferenceParameterView parameter = referenceParameterDao.findByCode(code);
        if (parameter == null) {
            throw AppException.notFound("Không tìm thấy chỉ tiêu");
        }
        return parameter;
    }

    public ReferenceParameterView create(
            java.util.UUID actorId, String code, String name, String unit, String category,
            BigDecimal physicalMin, BigDecimal physicalMax, String description) {
        validateRange(physicalMin, physicalMax);
        try {
            ReferenceParameterView created = transactions.execute(actorId, "Thêm chỉ tiêu", () -> {
                return referenceParameterDao.insert(
                        code, name, unit, category, physicalMin, physicalMax, description);
            });
            return created;
        } catch (DuplicateKeyException exception) {
            throw new AppException(409, "CONFLICT", "Mã chỉ tiêu đã tồn tại",
                    List.of(new vn.aiot.biochar.common.api.ApiErrorResponse.ErrorDetail(
                            "parameter_code", "Đã tồn tại")));
        }
    }

    public ReferenceParameterView update(java.util.UUID actorId, String code, ParameterPatch patch) {
        if (patch.fields().isEmpty()) {
            throw AppException.badRequest("Không có trường nào để cập nhật");
        }
        return transactions.execute(actorId, "Sửa chỉ tiêu", () -> {
            ReferenceParameterView current = referenceParameterDao.findByCodeForUpdate(code);
            if (current == null) {
                throw AppException.notFound("Không tìm thấy chỉ tiêu");
            }
            BigDecimal min = patch.fields().contains("physical_min") ? patch.physicalMin() : current.physicalMin();
            BigDecimal max = patch.fields().contains("physical_max") ? patch.physicalMax() : current.physicalMax();
            validateRange(min, max);

            Map<String, Object> values = new LinkedHashMap<>();
            if (patch.fields().contains("name_vi")) {
                values.put("name_vi", patch.nameVi());
            }
            if (patch.fields().contains("unit")) {
                values.put("unit", patch.unit());
            }
            if (patch.fields().contains("category")) {
                values.put("category", patch.category());
            }
            if (patch.fields().contains("physical_min")) {
                values.put("physical_min", patch.physicalMin());
            }
            if (patch.fields().contains("physical_max")) {
                values.put("physical_max", patch.physicalMax());
            }
            if (patch.fields().contains("description")) {
                values.put("description", patch.description());
            }

            return referenceParameterDao.update(code, values);
        });
    }

    private void validateRange(BigDecimal min, BigDecimal max) {
        if (min != null && max != null && min.compareTo(max) > 0) {
            throw new AppException(400, "VALIDATION_ERROR", "Khoảng giá trị không hợp lệ",
                    List.of(new vn.aiot.biochar.common.api.ApiErrorResponse.ErrorDetail(
                            "physical_min", "physical_min phải ≤ physical_max")));
        }
    }

    public static class ParameterPatch {
        private final List<String> fields = new ArrayList<>();
        private String nameVi;
        private String unit;
        private String category;
        private BigDecimal physicalMin;
        private BigDecimal physicalMax;
        private String description;

        @JsonProperty("name_vi")
        public void setNameVi(String value) {
            fields.add("name_vi");
            nameVi = value;
        }

        @JsonProperty("unit")
        public void setUnit(String value) {
            fields.add("unit");
            unit = value;
        }

        @JsonProperty("category")
        public void setCategory(String value) {
            fields.add("category");
            category = value;
        }

        @JsonProperty("physical_min")
        public void setPhysicalMin(BigDecimal value) {
            fields.add("physical_min");
            physicalMin = value;
        }

        @JsonProperty("physical_max")
        public void setPhysicalMax(BigDecimal value) {
            fields.add("physical_max");
            physicalMax = value;
        }

        @JsonProperty("description")
        public void setDescription(String value) {
            fields.add("description");
            description = value;
        }

        public List<String> fields() {
            return fields;
        }

        public String nameVi() {
            return nameVi;
        }

        public String unit() {
            return unit;
        }

        public String category() {
            return category;
        }

        public BigDecimal physicalMin() {
            return physicalMin;
        }

        public BigDecimal physicalMax() {
            return physicalMax;
        }

        public String description() {
            return description;
        }
    }
}
