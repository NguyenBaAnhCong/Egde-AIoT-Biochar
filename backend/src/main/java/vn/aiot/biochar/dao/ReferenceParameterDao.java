package vn.aiot.biochar.dao;

import java.util.List;
import java.util.Map;
import vn.aiot.biochar.dto.ReferenceParameterView;

public interface ReferenceParameterDao {

    List<ReferenceParameterView> findAll(String category);

    ReferenceParameterView findByCode(String code);

    ReferenceParameterView findByCodeForUpdate(String code);

    ReferenceParameterView insert(
        String code, String name, String unit, String category,
        java.math.BigDecimal physicalMin, java.math.BigDecimal physicalMax, String description);

    ReferenceParameterView update(String code, Map<String, Object> values);
}
