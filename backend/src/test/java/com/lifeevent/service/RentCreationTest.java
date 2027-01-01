package com.lifeevent.service;

import com.lifeevent.service.support.AbstractIntegrationTest;
import com.lifeevent.service.support.TestFixtures;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R 组：租赁创建（黑盒，等价类 + 边界值）。
 * 核心规则：四个关联对象必须存在、墓穴必须 empty、到期日必须晚于开始日、成功后墓穴转 rented。
 */
@DisplayName("R 租赁创建")
class RentCreationTest extends AbstractIntegrationTest {

    private String token;
    private int staffId;
    private int familyId;
    private int areaId;

    @BeforeEach
    void setUp() throws Exception {
        token = loginToken(fixtures.staff("admin"));
        staffId = fixtures.count("select min(staff_id) from staff");
        familyId = fixtures.family();
        areaId = fixtures.graveArea();
    }

    private Map<String, Object> rentBody(int deceasedId, int graveId, String start, String expire) {
        Map<String, Object> body = new HashMap<>();
        body.put("familyId", familyId);
        body.put("deceasedId", deceasedId);
        body.put("graveId", graveId);
        body.put("staffId", staffId);
        body.put("startDate", start);
        body.put("expireDate", expire);
        body.put("totalAmount", 12000.00);
        return body;
    }

    private ResultActions createRent(Map<String, Object> body) throws Exception {
        return apiPost("/api/rents", token, body);
    }

    @Test
    @DisplayName("R-01 正常办理租赁：订单落库为 active，墓穴状态变 rented")
    void createRentSucceeds() throws Exception {
        int deceasedId = fixtures.deceased(familyId);
        int graveId = fixtures.grave(areaId);

        assertCode(createRent(rentBody(deceasedId, graveId, "2026-01-01", "2027-01-01"))
                .andExpect(status().isOk()), 0);

        assertThat(fixtures.count("select count(*) from rent_record where grave_id=? and rent_status='active'", graveId))
                .isEqualTo(1);
        assertThat(fixtures.graveStatus(graveId)).isEqualTo("rented");
    }

    @Test
    @DisplayName("R-02 墓穴非空置时拒绝办理，且墓穴状态与订单数都不变（事务回滚）")
    void nonEmptyGraveIsRejected() throws Exception {
        int deceasedId = fixtures.deceased(familyId);
        int graveId = fixtures.grave(areaId, "rented");
        int before = fixtures.count("select count(*) from rent_record");

        var result = createRent(rentBody(deceasedId, graveId, "2026-01-01", "2027-01-01"))
                .andExpect(status().isBadRequest());
        assertCode(result, 400);
        assertThat(json(result).path("message").asText()).isEqualTo("只有空置墓穴可以办理租赁");

        assertThat(fixtures.count("select count(*) from rent_record")).isEqualTo(before);
        assertThat(fixtures.graveStatus(graveId)).isEqualTo("rented");
    }

    @Test
    @DisplayName("R-03 到期日等于开始日被拒绝（边界：必须严格晚于）")
    void expireEqualStartIsRejected() throws Exception {
        int deceasedId = fixtures.deceased(familyId);
        int graveId = fixtures.grave(areaId);

        var result = createRent(rentBody(deceasedId, graveId, "2026-01-01", "2026-01-01"))
                .andExpect(status().isBadRequest());
        assertThat(json(result).path("message").asText()).isEqualTo("到期日期必须晚于开始日期");
        assertThat(fixtures.graveStatus(graveId)).isEqualTo("empty");
    }

    @Test
    @DisplayName("R-04 到期日比开始日晚 1 天可以通过（另一侧边界）")
    void expireOneDayLaterSucceeds() throws Exception {
        int deceasedId = fixtures.deceased(familyId);
        int graveId = fixtures.grave(areaId);

        assertCode(createRent(rentBody(deceasedId, graveId, "2026-01-01", "2026-01-02"))
                .andExpect(status().isOk()), 0);
    }

    @Test
    @DisplayName("R-05 家属 / 逝者 / 员工 / 墓穴任一不存在都返回 400")
    void missingRelationsAreRejected() throws Exception {
        int deceasedId = fixtures.deceased(familyId);
        int graveId = fixtures.grave(areaId);

        Map<String, Object> noFamily = rentBody(deceasedId, graveId, "2026-01-01", "2027-01-01");
        noFamily.put("familyId", 999999);
        assertThat(json(createRent(noFamily).andExpect(status().isBadRequest())).path("message").asText())
                .isEqualTo("家属不存在");

        Map<String, Object> noDeceased = rentBody(deceasedId, graveId, "2026-01-01", "2027-01-01");
        noDeceased.put("deceasedId", 999999);
        assertThat(json(createRent(noDeceased).andExpect(status().isBadRequest())).path("message").asText())
                .isEqualTo("逝者不存在");

        Map<String, Object> noStaff = rentBody(deceasedId, graveId, "2026-01-01", "2027-01-01");
        noStaff.put("staffId", 999999);
        assertThat(json(createRent(noStaff).andExpect(status().isBadRequest())).path("message").asText())
                .isEqualTo("经办员工不存在");

        Map<String, Object> noGrave = rentBody(deceasedId, graveId, "2026-01-01", "2027-01-01");
        noGrave.put("graveId", 999999);
        assertThat(json(createRent(noGrave).andExpect(status().isBadRequest())).path("message").asText())
                .isEqualTo("墓穴不存在");

        assertThat(fixtures.graveStatus(graveId)).isEqualTo("empty");
    }

    @Test
    @DisplayName("R-06 同一逝者不能重复租赁（deceased_id 唯一约束）")
    void deceasedCannotRentTwice() throws Exception {
        int deceasedId = fixtures.deceased(familyId);

        assertCode(createRent(rentBody(deceasedId, fixtures.grave(areaId), "2026-01-01", "2027-01-01"))
                .andExpect(status().isOk()), 0);

        createRent(rentBody(deceasedId, fixtures.grave(areaId), "2026-01-01", "2027-01-01"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("R-07 同一墓穴无法开出第二条生效租赁（业务校验 + 库级唯一索引双保险）")
    void graveCannotHaveTwoActiveRents() throws Exception {
        int graveId = fixtures.grave(areaId);
        int firstDeceased = fixtures.deceased(familyId);

        assertCode(createRent(rentBody(firstDeceased, graveId, "2026-01-01", "2027-01-01"))
                .andExpect(status().isOk()), 0);
        assertThat(fixtures.count("select count(*) from rent_record where grave_id=?", graveId)).isEqualTo(1);

        // 路径 1：业务校验先行拦截（墓穴已不是 empty）
        int anotherDeceased = fixtures.deceased(familyId);
        var result = createRent(rentBody(anotherDeceased, graveId, "2026-01-01", "2027-01-01"))
                .andExpect(status().isBadRequest());
        assertThat(json(result).path("message").asText()).isEqualTo("只有空置墓穴可以办理租赁");

        // 路径 2：绕过业务层直接写库，验证 uk_rent_active_grave 生成列唯一索引确实生效
        assertThatThrownBy(() -> jdbcTemplate.update(
                "insert into rent_record (family_id, deceased_id, grave_id, staff_id, start_date, expire_date, total_amount) "
                        + "values (?,?,?,?, '2026-01-01','2027-01-01', 1000.00)",
                familyId, anotherDeceased, graveId, staffId))
                .as("同一墓穴第二条 active 订单应被唯一索引拒绝")
                .isInstanceOf(org.springframework.dao.DuplicateKeyException.class);
    }

    @Test
    @DisplayName("R-08 非法 ID（0 / 负数）返回 400，不能是 500")
    void illegalIdsAreRejected() throws Exception {
        int deceasedId = fixtures.deceased(familyId);
        int graveId = fixtures.grave(areaId);

        for (int badId : new int[]{0, -1}) {
            Map<String, Object> body = rentBody(deceasedId, graveId, "2026-01-01", "2027-01-01");
            body.put("graveId", badId);
            createRent(body).andExpect(status().isBadRequest());
        }
    }

    @Test
    @DisplayName("R-09 缺少必填字段返回 400（参数校验统一文案）")
    void missingRequiredFieldIsRejected() throws Exception {
        Map<String, Object> body = rentBody(fixtures.deceased(familyId), fixtures.grave(areaId), "2026-01-01", "2027-01-01");
        body.remove("startDate");

        var result = createRent(body).andExpect(status().isBadRequest());
        assertThat(json(result).path("message").asText()).isEqualTo("请求参数不完整或格式不正确");
    }

    @Test
    @DisplayName("R-10 日期格式非法时不崩溃（不返回 5xx）")
    void malformedDateDoesNotCrash() throws Exception {
        Map<String, Object> body = rentBody(fixtures.deceased(familyId), fixtures.grave(areaId), "not-a-date", "2027-01-01");

        int status = createRent(body).andReturn().getResponse().getStatus();
        assertThat(status).as("非法日期应被参数校验拒绝").isEqualTo(400);
    }

    @Test
    @DisplayName("R-11 租赁列表返回关联字段 camelCase 别名（契约不漂移）")
    void rentListKeepsCamelCaseAliases() throws Exception {
        int graveId = fixtures.grave(areaId);
        createRent(rentBody(fixtures.deceased(familyId), graveId, "2026-01-01", "2027-01-01"))
                .andExpect(status().isOk());

        var data = json(apiGet("/api/rents", token)).path("data");
        assertThat(data.path("total").asInt()).isEqualTo(1);
        var row = data.path("records").get(0);
        assertThat(row.has("familyName")).isTrue();
        assertThat(row.has("graveCode")).isTrue();
        assertThat(row.has("staffName")).isTrue();
        // base 列来自 select rr.*，因此是 snake_case；新增联表查询请显式写 AS camelCase 别名
        assertThat(row.has("rent_id")).isTrue();
        assertThat(row.path("start_date").asText()).isEqualTo(LocalDate.of(2026, 1, 1).toString());
    }
}
