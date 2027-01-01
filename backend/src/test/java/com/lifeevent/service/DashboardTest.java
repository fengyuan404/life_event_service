package com.lifeevent.service;

import com.lifeevent.service.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * D 组：看板与统计口径（黑盒，边界值 + 场景法）。
 * 覆盖空库、当月首末时刻、以及「看板数字」与「明细明总」是否一致。
 */
@DisplayName("D 看板与口径")
class DashboardTest extends AbstractIntegrationTest {

    private String token;
    private int staffId;

    @BeforeEach
    void setUp() throws Exception {
        token = loginToken(fixtures.staff("finance"));
        staffId = fixtures.count("select min(staff_id) from staff");
    }

    @Test
    @DisplayName("D-01 空库时各项统计为 0，本月收入为 0 而不是 null")
    void emptyDatabaseReturnsZeros() throws Exception {
        var data = json(apiGet("/api/dashboard/summary", token).andExpect(status().isOk())).path("data");

        assertThat(data.path("familyCount").asInt()).isZero();
        assertThat(data.path("deceasedCount").asInt()).isZero();
        assertThat(data.path("emptyGraveCount").asInt()).isZero();
        assertThat(data.path("activeRentCount").asInt()).isZero();
        assertThat(data.path("pendingBookCount").asInt()).isZero();
        assertThat(data.path("monthIncome").isNull()).isFalse();
        assertThat(data.path("monthIncome").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("D-02 当月第一天 00:00:00 与最后一天 23:59:59 的缴费都计入本月收入")
    void monthBoundariesAreIncluded() throws Exception {
        YearMonth month = YearMonth.now();
        LocalDateTime firstMoment = month.atDay(1).atStartOfDay();
        LocalDateTime lastMoment = month.atEndOfMonth().atTime(23, 59, 59);

        int familyId = fixtures.family();
        int areaId = fixtures.graveArea();
        int rentId = fixtures.rent(familyId, fixtures.deceased(familyId), fixtures.grave(areaId, "rented"), staffId);

        jdbcTemplate.update("insert into payment (rent_id, staff_id, pay_type, pay_method, pay_amount, pay_time, invoice_no) "
                + "values (?,?,'租赁费','现金',100.00,?,?)", rentId, staffId, firstMoment, "INV-FIRST-" + System.nanoTime());
        jdbcTemplate.update("insert into payment (rent_id, staff_id, pay_type, pay_method, pay_amount, pay_time, invoice_no) "
                + "values (?,?,'租赁费','现金',200.00,?,?)", rentId, staffId, lastMoment, "INV-LAST-" + System.nanoTime());

        var data = json(apiGet("/api/dashboard/summary", token)).path("data");
        assertThat(data.path("monthIncome").decimalValue()).isEqualByComparingTo("300.00");
    }

    @Test
    @DisplayName("D-03 上个月的缴费不计入本月收入（跨月边界）")
    void previousMonthIsExcluded() throws Exception {
        YearMonth month = YearMonth.now();
        LocalDateTime lastMonthEnd = month.minusMonths(1).atEndOfMonth().atTime(23, 59, 59);

        int familyId = fixtures.family();
        int areaId = fixtures.graveArea();
        int rentId = fixtures.rent(familyId, fixtures.deceased(familyId), fixtures.grave(areaId, "rented"), staffId);
        jdbcTemplate.update("insert into payment (rent_id, staff_id, pay_type, pay_method, pay_amount, pay_time, invoice_no) "
                + "values (?,?,'租赁费','现金',500.00,?,?)", rentId, staffId, lastMonthEnd, "INV-PREV-" + System.nanoTime());

        var data = json(apiGet("/api/dashboard/summary", token)).path("data");
        assertThat(data.path("monthIncome").decimalValue()).isEqualByComparingTo("0");
    }

    @Test
    @DisplayName("D-04 月度营收图与缴费明细细总口径一致")
    void monthIncomeChartMatchesPaymentDetail() throws Exception {
        LocalDateTime now = LocalDateTime.now().withNano(0);
        int familyId = fixtures.family();
        int areaId = fixtures.graveArea();
        int rentId = fixtures.rent(familyId, fixtures.deceased(familyId), fixtures.grave(areaId, "rented"), staffId);

        jdbcTemplate.update("insert into payment (rent_id, staff_id, pay_type, pay_method, pay_amount, pay_time, invoice_no) "
                + "values (?,?,'租赁费','现金',321.45,?,?)", rentId, staffId, now, "INV-CHART-" + System.nanoTime());

        var chart = json(apiGet("/api/dashboard/month-income", token)).path("data");
        String currentMonth = YearMonth.now().toString();

        java.math.BigDecimal chartTotal = java.math.BigDecimal.ZERO;
        for (var node : chart) {
            if (currentMonth.equals(node.path("incomeMonth").asText())) {
                chartTotal = chartTotal.add(node.path("totalIncome").decimalValue());
            }
        }
        assertThat(chartTotal).isEqualByComparingTo("321.45");
    }

    @Test
    @DisplayName("D-05 统计项与实际数据一致（家属/逝者/空置墓穴/生效租赁/待祭扫）")
    void summaryCountsMatchData() throws Exception {
        int familyId = fixtures.family();
        int areaId = fixtures.graveArea();
        int emptyGrave = fixtures.grave(areaId, "empty");
        int rentedGrave = fixtures.grave(areaId, "rented");
        fixtures.grave(areaId, "maintenance");
        fixtures.deceased(familyId);
        fixtures.deceased(familyId);
        fixtures.rent(familyId, fixtures.deceased(familyId), rentedGrave, staffId);
        fixtures.book(familyId, emptyGrave, staffId, "booked");
        fixtures.book(familyId, emptyGrave, staffId, "checked_in");

        var data = json(apiGet("/api/dashboard/summary", token)).path("data");

        assertThat(data.path("familyCount").asInt()).isEqualTo(1);
        assertThat(data.path("deceasedCount").asInt()).isEqualTo(3);
        assertThat(data.path("emptyGraveCount").asInt()).isEqualTo(1);
        assertThat(data.path("activeRentCount").asInt()).isEqualTo(1);
        assertThat(data.path("pendingBookCount").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("D-06 看板不使用请求参数，任何多余参数都不影响结果（幂等）")
    void summaryIgnoresUnknownParams() throws Exception {
        LocalDate today = LocalDate.now();
        assertThat(today).isNotNull();

        var plain = json(apiGet("/api/dashboard/summary", token)).path("data");
        var withParams = json(apiGet("/api/dashboard/summary?page=2&size=99&keyword=x", token)).path("data");

        assertThat(plain.toString()).isEqualTo(withParams.toString());
    }
}
