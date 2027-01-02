package com.lifeevent.service;

import com.lifeevent.service.support.AbstractIntegrationTest;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 第 1 步基建冒烟：证明测试库、DDL 脚本、Spring 上下文、MockMvc、登录拦截器都已正确接线。
 */
@DisplayName("基建冒烟")
class InfrastructureSmokeTest extends AbstractIntegrationTest {

    private static final List<String> EXPECTED_TABLES = List.of(
            "staff", "family", "deceased", "grave_area", "grave",
            "rent_record", "payment", "sacrifice_book");

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("测试库按 test-schema.sql 建出 8 张表 + 3 个视图，且为干净基线")
    void schemaReadyAndEmpty() {
        List<String> tables = jdbcTemplate.queryForList(
                "select table_name from information_schema.tables "
                        + "where table_schema = database() and table_type = 'BASE TABLE' "
                        + "order by table_name", String.class);

        assertThat(tables).containsExactlyInAnyOrderElementsOf(EXPECTED_TABLES);

        List<String> views = jdbcTemplate.queryForList(
                "select table_name from information_schema.views "
                        + "where table_schema = database() order by table_name", String.class);

        assertThat(views).containsExactly("v_empty_grave", "v_month_income", "v_rent_expire");

        // 干净基线：没有任何种子数据，每个用例自建所需数据
        for (String table : EXPECTED_TABLES) {
            Integer count = jdbcTemplate.queryForObject("select count(*) from " + table, Integer.class);
            assertThat(count).as("表 %s 应为空", table).isZero();
        }
    }

    @Test
    @DisplayName("测试库与业务库相互隔离")
    void isolatedFromBusinessDatabase() {
        String current = jdbcTemplate.queryForObject("select database()", String.class);
        assertThat(current).isEqualTo("life_event_service_test");
    }
}
