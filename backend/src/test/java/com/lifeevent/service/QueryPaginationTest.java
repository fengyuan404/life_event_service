package com.lifeevent.service;

import com.lifeevent.service.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Q 组：查询与分页（黑盒，边界值）。
 * 覆盖 keyword 匹配、page/size 边界、排序稳定性、到期提醒 90 天阈值。
 */
@DisplayName("Q 查询与分页")
class QueryPaginationTest extends AbstractIntegrationTest {

    private String token;
    private int staffId;

    @BeforeEach
    void setUp() throws Exception {
        token = loginToken(fixtures.staff("admin"));
        staffId = fixtures.count("select min(staff_id) from staff");
    }

    @Test
    @DisplayName("Q-01 keyword 命中家属姓名")
    void keywordHits() throws Exception {
        int familyId = fixtures.family();
        String name = jdbcTemplate.queryForObject("select family_name from family where family_id=?", String.class, familyId);

        var data = json(apiGet("/api/families?keyword=" + name + "&page=1&size=10", token)).path("data");
        assertThat(data.path("total").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("Q-02 keyword 不命中时返回空列表且 total=0")
    void keywordMisses() throws Exception {
        fixtures.family();

        var data = json(apiGet("/api/families?keyword=一定查不到的关键词", token)).path("data");
        assertThat(data.path("total").asInt()).isZero();
        assertThat(data.path("records")).isEmpty();
    }

    @Test
    @DisplayName("Q-03 keyword 为纯空格时等同于不过滤")
    void blankKeywordIsIgnored() throws Exception {
        fixtures.family();
        fixtures.family();

        var filtered = json(apiGet("/api/families", token, java.util.Map.of("keyword", "   "))).path("data");
        var all = json(apiGet("/api/families", token)).path("data");

        assertThat(filtered.path("total").asInt()).isEqualTo(all.path("total").asInt());
    }

    @Test
    @DisplayName("Q-04 page 边界（1 / 0 / 负数 / 超出总页数）不返回 5xx")
    void pageBoundaries() throws Exception {
        fixtures.family();

        int normal = apiGet("/api/families?page=1&size=10", token).andReturn().getResponse().getStatus();
        assertThat(normal).isEqualTo(200);

        for (int badPage : new int[]{0, -1, 999}) {
            int status = apiGet("/api/families?page=" + badPage + "&size=10", token)
                    .andReturn().getResponse().getStatus();
            assertThat(status).as("page=%s 不应返回 5xx", badPage).isLessThan(500);
        }
    }

    @Test
    @DisplayName("Q-05 size 边界（1 / 0 / 1000）不返回 5xx，且 size=1 真的只返回 1 条")
    void sizeBoundaries() throws Exception {
        fixtures.family();
        fixtures.family();

        var one = json(apiGet("/api/families?page=1&size=1", token)).path("data");
        assertThat(one.path("records").size()).isEqualTo(1);
        assertThat(one.path("size").asInt()).isEqualTo(1);

        for (int size : new int[]{0, 1000}) {
            int status = apiGet("/api/families?page=1&size=" + size, token).andReturn().getResponse().getStatus();
            assertThat(status).as("size=%s 不应返回 5xx", size).isLessThan(500);
        }
    }

    @Test
    @DisplayName("Q-06 列表按主键倒序，排序稳定（同值记录顺序不抖动）")
    void orderingIsStable() throws Exception {
        fixtures.family();
        fixtures.family();

        var first = json(apiGet("/api/families?page=1&size=10", token)).path("data").path("records");
        var second = json(apiGet("/api/families?page=1&size=10", token)).path("data").path("records");

        assertThat(first.toString()).isEqualTo(second.toString());
        int topId = first.get(0).path("familyId").asInt();
        int nextId = first.get(1).path("familyId").asInt();
        assertThat(topId).isGreaterThan(nextId);
    }

    @Test
    @DisplayName("Q-07 到期提醒阈值 90 天：今天到期与第 90 天在内，第 91 天在外")
    void expiringRentBoundary() throws Exception {
        LocalDate today = LocalDate.now();
        int familyId = fixtures.family();
        int areaId = fixtures.graveArea();

        int todayRent = fixtures.rent(familyId, fixtures.deceased(familyId), fixtures.grave(areaId, "rented"),
                staffId, today.minusYears(1), today, "active");
        int day90 = fixtures.rent(familyId, fixtures.deceased(familyId), fixtures.grave(areaId, "rented"),
                staffId, today.minusYears(1), today.plusDays(90), "active");
        int day91 = fixtures.rent(familyId, fixtures.deceased(familyId), fixtures.grave(areaId, "rented"),
                staffId, today.minusYears(1), today.plusDays(91), "active");

        var rows = json(apiGet("/api/rents/expiring", token)).path("data");
        String ids = rows.toString();

        assertThat(ids).contains("\"rent_id\":" + todayRent);
        assertThat(ids).as("第 90 天应包含").contains("\"rent_id\":" + day90);
        assertThat(ids).as("第 91 天不应包含").doesNotContain("\"rent_id\":" + day91);
    }

    @Test
    @DisplayName("Q-08 已取消的租赁不进入续费提醒（只看 active）")
    void cancelledRentIsNotInExpiringList() throws Exception {
        LocalDate today = LocalDate.now();
        int familyId = fixtures.family();
        int areaId = fixtures.graveArea();
        int cancelled = fixtures.rent(familyId, fixtures.deceased(familyId), fixtures.grave(areaId, "rented"),
                staffId, today.minusYears(1), today.plusDays(10), "cancelled");

        var rows = json(apiGet("/api/rents/expiring", token)).path("data");
        assertThat(rows.toString()).doesNotContain("\"rent_id\":" + cancelled);
    }

    @Test
    @DisplayName("Q-09 到期日已过的有效租赁不进入 90 天提醒（提醒只讲未来）")
    void overdueRentIsNotInExpiringList() throws Exception {
        LocalDate today = LocalDate.now();
        int familyId = fixtures.family();
        int areaId = fixtures.graveArea();
        int overdue = fixtures.rent(familyId, fixtures.deceased(familyId), fixtures.grave(areaId, "rented"),
                staffId, today.minusYears(2), today.minusDays(1), "active");

        var rows = json(apiGet("/api/rents/expiring", token)).path("data");
        assertThat(rows.toString()).as("到期日已过的 active 订单不应被算作即将到期")
                .doesNotContain("\"rent_id\":" + overdue);
    }
}
