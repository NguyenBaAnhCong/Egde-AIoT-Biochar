package vn.aiot.biochar.dao;

import java.util.List;

/**
 * Generic DAO cấp 1 theo mẫu Thiet_Ke_Quan_Ly_UAV.
 */
public interface IGenericDao<Pk, Entity> {

    Entity create(Entity entity);

    Entity update(Entity entity);

    void delete(Pk id);

    Entity getById(Pk id);

    List<Entity> getAll();

    List<Entity> getAll(String orderBy, String orderType);

    List<Entity> getAll(Integer offset, Integer limit);

    List<Entity> getAll(Integer offset, Integer limit, String orderBy, String orderType);

    long count();
}
