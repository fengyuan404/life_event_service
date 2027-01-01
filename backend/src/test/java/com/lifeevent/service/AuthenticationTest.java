package com.lifeevent.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.lifeevent.service.support.AbstractIntegrationTest;
import com.lifeevent.service.support.TestFixtures;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * A 组：认证（黑盒，8 条）。
 * 覆盖登录成功/失败、token 生命周期的边界，以及 401 响应不泄露内部信息。
 */
@DisplayName("A 认证")
class AuthenticationTest extends AbstractIntegrationTest {

    @Test
    @DisplayName("A-01 登录成功返回 token / staffId / staffName / role")
    void loginSuccessReturnsProfile() throws Exception {
        TestFixtures.Staff staff = fixtures.staff("receptionist");

        var result = login(staff.username(), staff.password()).andExpect(status().isOk());
        assertCode(result, 0);

        JsonNode data = json(result).path("data");
        assertThat(data.path("token").asText()).isNotBlank();
        assertThat(data.path("staffId").asInt()).isEqualTo(staff.id());
        assertThat(data.path("staffName").asText()).isEqualTo("测试receptionist");
        assertThat(data.path("role").asText()).isEqualTo("receptionist");
    }

    @Test
    @DisplayName("A-02 密码错误返回 400，且提示不区分账号是否存在")
    void wrongPasswordIsRejected() throws Exception {
        TestFixtures.Staff staff = fixtures.staff("admin");

        var result = login(staff.username(), "wrong-password").andExpect(status().isBadRequest());
        assertCode(result, 400);
        assertThat(json(result).path("message").asText()).isEqualTo("账号或密码错误，或账号已停用");
    }

    @Test
    @DisplayName("A-03 账号不存在返回 400")
    void unknownUserIsRejected() throws Exception {
        var result = login("no-such-user", "whatever").andExpect(status().isBadRequest());
        assertCode(result, 400);
    }

    @Test
    @DisplayName("A-04 账号已停用不能登录")
    void disabledStaffCannotLogin() throws Exception {
        TestFixtures.Staff disabled = fixtures.disabledStaff();

        var result = login(disabled.username(), disabled.password()).andExpect(status().isBadRequest());
        assertCode(result, 400);
    }

    @Test
    @DisplayName("A-05 未携带 token 访问受保护接口返回 401")
    void missingTokenIsRejected() throws Exception {
        mockMvc.perform(get("/api/dashboard/summary"))
                .andExpect(status().isUnauthorized());

        // 对照组：带上合法 token 后不再 401
        String token = loginToken(fixtures.staff("admin"));
        apiGet("/api/dashboard/summary", token).andExpect(status().isOk());
    }

    @Test
    @DisplayName("A-06 伪造 / 空 token 一律 401")
    void forgedTokenIsRejected() throws Exception {
        apiGet("/api/dashboard/summary", "forged-token-value").andExpect(status().isUnauthorized());
        apiGet("/api/dashboard/summary", "").andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("A-07 登出后旧 token 立即失效")
    void tokenInvalidAfterLogout() throws Exception {
        String token = loginToken(fixtures.staff("admin"));
        apiGet("/api/dashboard/summary", token).andExpect(status().isOk());

        assertCode(apiPost("/api/auth/logout", token, null).andExpect(status().isOk()), 0);

        apiGet("/api/dashboard/summary", token).andExpect(status().isUnauthorized());
    }

    @Test
    @DisplayName("A-08 401 响应体不泄露异常类型、堆栈或数据库信息")
    void unauthorizedResponseLeaksNothing() throws Exception {
        String body = mockMvc.perform(get("/api/dashboard/summary"))
                .andExpect(status().isUnauthorized())
                .andReturn().getResponse().getContentAsString(java.nio.charset.StandardCharsets.UTF_8);

        assertThat(body).isNotBlank();
        assertThat(body).doesNotContainIgnoringCase("exception");
        assertThat(body).doesNotContainIgnoringCase("sql");
        assertThat(body).doesNotContain("java.");
        assertThat(body).doesNotContain("com.lifeevent");
        assertThat(body).doesNotContain("life_event_service");
        assertThat(objectMapper.readTree(body).path("code").asInt()).isEqualTo(401);
    }

    @Test
    @DisplayName("A-09 CORS 预检（OPTIONS）不被登录拦截器拦下")
    void corsPreflightBypassesAuth() throws Exception {
        int status = mockMvc.perform(options("/api/families")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "GET")
                        .contentType(MediaType.TEXT_PLAIN))
                .andReturn().getResponse().getStatus();

        assertThat(status).as("预检请求应放行，不应是 401/403").isNotIn(401, 403);
    }
}
