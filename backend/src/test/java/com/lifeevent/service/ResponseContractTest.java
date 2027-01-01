package com.lifeevent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifeevent.service.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * C 组：响应契约（黑盒，等价类）。
 * 保证所有接口走同一套 {@code {code, message, data}} 与 {@code {records, total, page, size}} 包裹，
 * 且业务码与 HTTP 状态码不打架。
 */
@DisplayName("C 响应契约")
class ResponseContractTest extends AbstractIntegrationTest {

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = loginToken(fixtures.staff("admin"));
    }

    @Test
    @DisplayName("C-01 成功响应统一为 code=0 / message=ok / 带 data 字段")
    void successEnvelope() throws Exception {
        JsonNode body = json(apiGet("/api/families", token).andExpect(status().isOk()));

        assertThat(body.path("code").asInt()).isZero();
        assertThat(body.path("message").asText()).isEqualTo("ok");
        assertThat(body.has("data")).isTrue();
    }

    @Test
    @DisplayName("C-02 分页响应包含 records / total / page / size 四个字段")
    void pageEnvelope() throws Exception {
        fixtures.family();

        JsonNode data = json(apiGet("/api/families?page=1&size=10", token)).path("data");

        assertThat(data.has("records")).isTrue();
        assertThat(data.has("total")).isTrue();
        assertThat(data.path("page").asLong()).isEqualTo(1);
        assertThat(data.path("size").asLong()).isEqualTo(10);
        assertThat(data.path("total").asInt()).isEqualTo(1);
    }

    @Test
    @DisplayName("C-03 访问不存在的路由返回 404 包裹，不能是 500")
    void unknownRouteIsNotFound() throws Exception {
        var result = apiGet("/api/no-such-endpoint", token).andExpect(status().isNotFound());
        assertThat(json(result).path("code").asInt()).isEqualTo(404);
    }

    @Test
    @DisplayName("C-06 方法不支持时返回 405 包裹（如对 /api/families/{id} 发 GET）")
    void unsupportedMethodIsRejected() throws Exception {
        var result = apiGet("/api/families/999999", token).andExpect(status().isMethodNotAllowed());
        assertThat(json(result).path("code").asInt()).isEqualTo(405);
    }

    @Test
    @DisplayName("C-04 未登录 401 与无权限 403 的业务码与 HTTP 状态一致")
    void authFailureCodesMatchHttpStatus() throws Exception {
        var unauthorized = mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                .get("/api/families"));
        assertThat(unauthorized.andReturn().getResponse().getStatus()).isEqualTo(401);
        assertThat(json(unauthorized).path("code").asInt()).isEqualTo(401);
        assertThat(json(unauthorized).path("data").isNull()).isTrue();

        String financeToken = loginToken(fixtures.staff("finance"));
        var forbidden = apiGet("/api/families", financeToken);
        assertThat(forbidden.andReturn().getResponse().getStatus()).isEqualTo(403);
        assertThat(json(forbidden).path("code").asInt()).isEqualTo(403);
    }

    @Test
    @DisplayName("C-05 所有列表接口都返回同一套分页包裹")
    void allListEndpointsSharePageEnvelope() throws Exception {
        for (String path : new String[]{"/api/families", "/api/deceased", "/api/grave-areas",
                "/api/graves", "/api/rents", "/api/payments", "/api/sacrifice-books"}) {
            JsonNode data = json(apiGet(path, token)).path("data");
            assertThat(data.has("records")).as("%s 应返回分页包裹", path).isTrue();
            assertThat(data.has("total")).as("%s 应返回 total", path).isTrue();
        }
    }
}
