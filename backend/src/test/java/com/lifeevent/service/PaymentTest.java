package com.lifeevent.service;

import com.lifeevent.service.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.ResultActions;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * M 组：缴费登记（黑盒，边界值 + 错误推测）。
 * 核心规则：订单与收款人必须存在、金额 > 0、票据编号唯一。
 */
@DisplayName("M 缴费登记")
class PaymentTest extends AbstractIntegrationTest {

    private String token;
    private int staffId;
    private int rentId;

    @BeforeEach
    void setUp() throws Exception {
        token = loginToken(fixtures.staff("finance"));
        staffId = fixtures.count("select min(staff_id) from staff");
        int familyId = fixtures.family();
        int areaId = fixtures.graveArea();
        rentId = fixtures.rent(familyId, fixtures.deceased(familyId),
                fixtures.grave(areaId, "rented"), staffId);
    }

    private Map<String, Object> body(Object amount, String invoiceNo) {
        Map<String, Object> body = new HashMap<>();
        body.put("rentId", rentId);
        body.put("staffId", staffId);
        body.put("payType", "租赁费");
        body.put("payMethod", "现金");
        body.put("payAmount", amount);
        body.put("payTime", "2026-03-01T10:00:00");
        body.put("invoiceNo", invoiceNo);
        return body;
    }

    private ResultActions pay(Map<String, Object> body) throws Exception {
        return apiPost("/api/payments", token, body);
    }

    @Test
    @DisplayName("M-01 正常登记缴费成功并落库")
    void createPaymentSucceeds() throws Exception {
        int before = fixtures.count("select count(*) from payment");

        assertCode(pay(body(1000.00, "INV-" + System.nanoTime())).andExpect(status().isOk()), 0);

        assertThat(fixtures.count("select count(*) from payment")).isEqualTo(before + 1);
    }

    @Test
    @DisplayName("M-02 金额 0.00 被拒绝（边界：必须 > 0）")
    void zeroAmountIsRejected() throws Exception {
        var result = pay(body(0.00, "INV-" + System.nanoTime())).andExpect(status().isBadRequest());
        assertThat(json(result).path("code").asInt()).isEqualTo(400);
    }

    @Test
    @DisplayName("M-03 金额为负被拒绝")
    void negativeAmountIsRejected() throws Exception {
        pay(body(-0.01, "INV-" + System.nanoTime())).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("M-04 金额最小合法值 0.01 可以通过（另一侧边界）")
    void minimalAmountSucceeds() throws Exception {
        assertCode(pay(body(0.01, "INV-" + System.nanoTime())).andExpect(status().isOk()), 0);
    }

    @Test
    @DisplayName("M-05 金额超出 DECIMAL(10,2) 上限时返回 400，不能是 500")
    void overflowingAmountIsRejected() throws Exception {
        pay(body(100000000.00, "INV-" + System.nanoTime())).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("M-06 租赁订单不存在返回 400")
    void missingRentIsRejected() throws Exception {
        Map<String, Object> body = body(1000.00, "INV-" + System.nanoTime());
        body.put("rentId", 999999);

        var result = pay(body).andExpect(status().isBadRequest());
        assertThat(json(result).path("message").asText()).isEqualTo("租赁订单不存在");
    }

    @Test
    @DisplayName("M-07 收款员工不存在返回 400")
    void missingStaffIsRejected() throws Exception {
        Map<String, Object> body = body(1000.00, "INV-" + System.nanoTime());
        body.put("staffId", 999999);

        var result = pay(body).andExpect(status().isBadRequest());
        assertThat(json(result).path("message").asText()).isEqualTo("收款员工不存在");
    }

    @Test
    @DisplayName("M-08 票据编号重复返回 400 且给出可读原因")
    void duplicatedInvoiceIsRejected() throws Exception {
        String invoiceNo = "INV-DUP-" + System.nanoTime();
        assertCode(pay(body(1000.00, invoiceNo)).andExpect(status().isOk()), 0);

        var result = pay(body(2000.00, invoiceNo)).andExpect(status().isBadRequest());
        assertCode(result, 400);
        assertThat(json(result).path("message").asText()).contains("票据编号");
    }

    @Test
    @DisplayName("M-09 缴费类型非法枚举值返回 400，不能是 500")
    void illegalPayTypeIsRejected() throws Exception {
        Map<String, Object> body = body(1000.00, "INV-" + System.nanoTime());
        body.put("payType", "不存在的类型");

        pay(body).andExpect(status().isBadRequest());
    }
}
