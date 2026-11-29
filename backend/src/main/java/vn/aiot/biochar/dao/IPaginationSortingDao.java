package vn.aiot.biochar.dao;

import java.util.List;

/**
 * Generic DAO cấp 2: phân trang, sắp xếp và tìm kiếm.
 */
public interface IPaginationSortingDao<Pk, Entity> extends IGenericDao<Pk, Entity> {

    List<Entity> search(String queryStr, Integer limit, Integer offset, String orderBy, String orderType);

    long countSearch(String queryStr);
}
