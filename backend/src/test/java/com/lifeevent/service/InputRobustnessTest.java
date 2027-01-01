package com.lifeevent.service;

import com.lifeevent.service.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * I 组：输入健壮性（黑盒，边界值 + 错误推测）。
 * 只要求「不 5xx、不落脏数据、能存能取」，不追求业务规则之外的额外约束。
 */
@DisplayName("I 输入健壮性")
class InputRobustnessTest extends AbstractIntegrationTest {

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = loginToken(fixtures.staff("admin"));
    }

    private Map<String, Object> familyBody(String name, String idCard) {
        Map<String, Object> body = new HashMap<>();
        body.put("familyName", name);
        body.put("gender", "男");
        body.put("phone", "13600001111");
        body.put("idCard", idCard);
        body.put("address", "测试地址");
        return body;
    }

    @Test
    @DisplayName("I-01 家属姓名超出列长度（51 字）返回 400，不能是 500")
    void tooLongNameIsRejected() throws Exception {
        String longName = "长".repeat(51);

        apiPost("/api/families", token, familyBody(longName, "ID" + System.nanoTime()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("I-02 姓名正好 50 字（列上限）可以保存")
    void maxLengthNameIsAccepted() throws Exception {
        String maxName = "长".repeat(50);

        assertCode(apiPost("/api/families", token, familyBody(maxName, "ID" + System.nanoTime()))
                .andExpect(status().isOk()), 0);
    }

    @Test
    @DisplayName("I-03 姓名空串被拒绝（@NotBlank 生效）")
    void blankNameIsRejected() throws Exception {
        apiPost("/api/families", token, familyBody("   ", "ID" + System.nanoTime()))
                .andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("I-04 emoji 与中文能正确保存并按原样取回（utf8mb4 链路）")
    void emojiSurvivesRoundTrip() throws Exception {
        String name = "家属🙏测试" + System.nanoTime() % 1000;

        assertCode(apiPost("/api/families", token, familyBody(name, "ID" + System.nanoTime()))
                .andExpect(status().isOk()), 0);

        var data = json(apiGet("/api/families", token, java.util.Map.of("keyword", name))).path("data");
        assertThat(data.path("total").asInt()).isEqualTo(1);
        assertThat(data.path("records").get(0).path("familyName").asText()).isEqualTo(name);
    }

    @Test
    @DisplayName("I-05 缴费金额超过两位小数时按分四舍五入落库，不报错")
    void extraDecimalPlacesAreRounded() throws Exception {
        String financeToken = loginToken(fixtures.staff("finance"));
        int staffId = fixtures.count("select min(staff_id) from staff");
        int familyId = fixtures.family();
        int areaId = fixtures.graveArea();
        int rentId = fixtures.rent(familyId, fixtures.deceased(familyId), fixtures.grave(areaId, "rented"), staffId);

        Map<String, Object> body = new HashMap<>();
        body.put("rentId", rentId);
        body.put("staffId", staffId);
        body.put("payType", "租赁费");
        body.put("payMethod", "现金");
        body.put("payAmount", 1000.999);
        body.put("payTime", "2026-05-01T10:00:00");
        body.put("invoiceNo", "INV-ROUND-" + System.nanoTime());

        assertCode(apiPost("/api/payments", financeToken, body).andExpect(status().isOk()), 0);

        assertThat(jdbcTemplate.queryForObject(
                "select pay_amount from payment where invoice_no like 'INV-ROUND-%'", java.math.BigDecimal.class))
                .isEqualByComparingTo("1001.00");
    }

    @Test
    @DisplayName("I-06 空请求体返回 400，不能是 500")
    void emptyBodyIsRejected() throws Exception {
        apiPost("/api/families", token, "").andExpect(status().isBadRequest());
        apiPost("/api/rents", token, "").andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("I-07 请求体是非法 JSON 时返回 400，不能是 500")
    void malformedJsonIsRejected() throws Exception {
        apiPost("/api/families", token, "{not-json").andExpect(status().isBadRequest());
    }
}
