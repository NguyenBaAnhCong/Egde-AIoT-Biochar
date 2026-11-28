package vn.aiot.biochar.dao;

import vn.aiot.biochar.dto.DashboardData;

public interface DashboardDao {

    DashboardData findSummary();
}
