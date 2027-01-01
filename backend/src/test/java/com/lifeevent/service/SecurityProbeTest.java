package com.lifeevent.service;

import com.lifeevent.service.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

/**
 * SEC 组：轻量安全探测（黑盒，错误推测）。
 *
 * <p>不是渗透测试，只覆盖「注入串不炸、错误不泄露内部信息、权限不可绕过路径穿越」这三个最低限度冒烟。
 */
@DisplayName("SEC 安全探测")
class SecurityProbeTest extends AbstractIntegrationTest {

    private String adminToken;

    @BeforeEach
    void setUp() throws Exception {
        adminToken = loginToken(fixtures.staff("admin"));
    }

    @Test
    @DisplayName("SEC-01 SQL 注入串作为查询条件不会 5xx，也不会绕过过滤返回全表")
    void sqlInjectionStringIsHarmless() throws Exception {
        fixtures.family();
        fixtures.family();

        String payload = URLEncoder.encode("' OR 1=1 --", StandardCharsets.UTF_8);
        var result = apiGet("/api/families?keyword=" + payload, adminToken);

        int status = result.andReturn().getResponse().getStatus();
        assertThat(status).as("注入串不应引发 5xx").isLessThan(500);

        if (status == 200) {
            assertThat(json(result).path("data").path("total").asInt())
                    .as("参数化查询下注入串应命中 0 条，而不是返回全表")
                    .isZero();
        }
    }

    @Test
    @DisplayName("SEC-02 XSS 串被原样存储，但响应始终是 application/json（浏览器不会当 HTML 执行）")
    void xssPayloadStaysJson() throws Exception {
        String payload = "<script>alert(1)</script>" + System.nanoTime();
        Map<String, Object> body = new HashMap<>();
        body.put("familyName", payload);
        body.put("gender", "男");
        body.put("phone", "13500001111");
        body.put("idCard", "XSS" + System.nanoTime());
        body.put("address", "测试地址");

        assertCode(apiPost("/api/families", adminToken, body), 0);

        var response = apiGet("/api/families", adminToken).andReturn().getResponse();
        assertThat(response.getContentType()).contains("application/json");
    }

    @Test
    @DisplayName("SEC-03 400 / 401 / 403 响应体不含类名、堆栈、SQL 或表名")
    void errorResponsesDoNotLeakInternals() throws Exception {
        String badBody = apiPost("/api/families", adminToken, "{broken").andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
        String noAuth = mockMvc.perform(get("/api/families")).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);
        String financeToken = loginToken(fixtures.staff("finance"));
        String forbidden = apiGet("/api/families", financeToken).andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);

        for (String body : new String[]{badBody, noAuth, forbidden}) {
            assertThat(body).doesNotContainIgnoringCase("java.");
            assertThat(body).doesNotContainIgnoringCase("exception");
            assertThat(body).doesNotContainIgnoringCase("select ");
            assertThat(body).doesNotContain("com.lifeevent");
            assertThat(body).doesNotContain("life_event_service");
        }
    }

    @Test
    @DisplayName("SEC-04 用 .. 拼接路径不能绕过权限（无权限角色依旧进不去）")
    void pathTraversalCannotBypassPermission() throws Exception {
        String receptionistToken = loginToken(fixtures.staff("receptionist"));

        int status = mockMvc.perform(get("/api/families/../payments").header(AUTH_HEADER, receptionistToken))
                .andReturn().getResponse().getStatus();

        assertThat(status).as("不得因路径拼接而放行缴费接口").isIn(400, 403, 404);
    }

    @Test
    @DisplayName("SEC-05 越权探测不泄露资源是否存在（403 优先于 404）")
    void forbiddenTakesPrecedenceOverNotFound() throws Exception {
        String receptionistToken = loginToken(fixtures.staff("receptionist"));

        int existing = apiGet("/api/payments", receptionistToken).andReturn().getResponse().getStatus();
        assertThat(existing).isEqualTo(403);
    }

    @Test
    @DisplayName("SEC-06 响应体不包含服务器版本、驱动版本等指纹")
    void noFingerprintsInErrors() throws Exception {
        String body = apiPost("/api/families", adminToken, "{broken").andReturn()
                .getResponse().getContentAsString(StandardCharsets.UTF_8);

        assertThat(body).doesNotContainIgnoringCase("mysql");
        assertThat(body).doesNotContainIgnoringCase("tomcat");
        assertThat(body).doesNotContainIgnoringCase("h2");
        assertThat(body).doesNotContainIgnoringCase("8.0");
    }
}
