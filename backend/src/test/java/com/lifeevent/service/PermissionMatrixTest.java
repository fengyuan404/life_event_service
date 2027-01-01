package com.lifeevent.service;

import com.lifeevent.service.support.AbstractIntegrationTest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.test.web.servlet.ResultActions;

import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * P 组：权限矩阵（黑盒，判定表法）。
 *
 * <p>期望值来自《前后端项目开发大纲》的角色定义，不参考 AuthInterceptor 的实现：
 * admin 全部；receptionist 家属/逝者/租赁/祭扫 + 墓穴与墓区查询 + 看板统计；
 * finance 缴费 + 租赁查询 + 营收统计 + 员工下拉。
 *
 * <p>断言口径只看「是否 403」：放行的接口允许返回 400（参数不合法）甚至 500，
 * 因为本组测的是权限边界，不是业务正确性。
 */
@DisplayName("P 权限矩阵")
class PermissionMatrixTest extends AbstractIntegrationTest {

    private String adminToken;
    private String receptionistToken;
    private String financeToken;

    @BeforeEach
    void loginAllRoles() throws Exception {
        adminToken = loginToken(fixtures.staff("admin"));
        receptionistToken = loginToken(fixtures.staff("receptionist"));
        financeToken = loginToken(fixtures.staff("finance"));
    }

    private record Endpoint(String method, String path, Set<String> allowed) {
    }

    private static Endpoint ep(String method, String path, String... allowed) {
        return new Endpoint(method, path, Set.of(allowed));
    }

    private static final List<Endpoint> MATRIX = List.of(
            ep("GET", "/api/version", "admin", "receptionist", "finance"),
            ep("GET", "/api/dashboard/summary", "admin", "receptionist", "finance"),
            ep("GET", "/api/dashboard/month-income", "admin", "receptionist", "finance"),
            ep("GET", "/api/families", "admin", "receptionist"),
            ep("POST", "/api/families", "admin", "receptionist"),
            ep("PUT", "/api/families/1", "admin", "receptionist"),
            ep("DELETE", "/api/families/1", "admin", "receptionist"),
            ep("GET", "/api/deceased", "admin", "receptionist"),
            ep("POST", "/api/deceased", "admin", "receptionist"),
            ep("PUT", "/api/deceased/1", "admin", "receptionist"),
            ep("GET", "/api/grave-areas", "admin", "receptionist"),
            ep("POST", "/api/grave-areas", "admin"),
            ep("PUT", "/api/grave-areas/1", "admin"),
            ep("GET", "/api/graves", "admin", "receptionist"),
            ep("GET", "/api/graves/empty", "admin", "receptionist"),
            ep("POST", "/api/graves", "admin"),
            ep("PUT", "/api/graves/1", "admin"),
            ep("GET", "/api/rents", "admin", "receptionist", "finance"),
            ep("GET", "/api/rents/expiring", "admin", "receptionist", "finance"),
            ep("POST", "/api/rents", "admin", "receptionist"),
            ep("PUT", "/api/rents/1", "admin", "receptionist"),
            ep("GET", "/api/payments", "admin", "finance"),
            ep("POST", "/api/payments", "admin", "finance"),
            ep("GET", "/api/sacrifice-books", "admin", "receptionist"),
            ep("POST", "/api/sacrifice-books", "admin", "receptionist"),
            ep("PUT", "/api/sacrifice-books/1/checkin", "admin", "receptionist"),
            ep("PUT", "/api/sacrifice-books/1/cancel", "admin", "receptionist"),
            ep("GET", "/api/staff", "admin", "receptionist", "finance")
    );

    static Stream<Arguments> matrix() {
        return MATRIX.stream().flatMap(endpoint -> Stream.of(
                Arguments.of(endpoint, "admin"),
                Arguments.of(endpoint, "receptionist"),
                Arguments.of(endpoint, "finance")));
    }

    @ParameterizedTest(name = "P-01 {1} {0}")
    @MethodSource("matrix")
    @DisplayName("P-01 三角色 × 全部 27 个接口的访问结果符合权限设计")
    void permissionMatrix(Endpoint endpoint, String role) throws Exception {
        String token = switch (role) {
            case "admin" -> adminToken;
            case "receptionist" -> receptionistToken;
            default -> financeToken;
        };

        int status = call(endpoint, token).andReturn().getResponse().getStatus();

        if (endpoint.allowed().contains(role)) {
            assertThat(status)
                    .as("%s %s 对 %s 应放行（允许 400/500，但不该是 401/403）", role, endpoint.method(), endpoint.path())
                    .isNotIn(401, 403);
        } else {
            assertThat(status)
                    .as("%s %s 对 %s 应返回 403", role, endpoint.method(), endpoint.path())
                    .isEqualTo(403);
        }
    }

    private ResultActions call(Endpoint endpoint, String token) throws Exception {
        return switch (endpoint.method()) {
            case "GET" -> apiGet(endpoint.path(), token);
            case "POST" -> apiPost(endpoint.path(), token, "{}");
            case "PUT" -> apiPut(endpoint.path(), token, "{}");
            case "DELETE" -> apiDelete(endpoint.path(), token);
            default -> throw new IllegalStateException("未支持的方法：" + endpoint.method());
        };
    }

    @Test
    @DisplayName("P-02 接待员能看统计看板的月度营收图（菜单可见即可用）")
    void receptionistCanReadDashboardIncome() throws Exception {
        apiGet("/api/dashboard/month-income", receptionistToken).andExpect(status().isOk());
    }

    @Test
    @DisplayName("P-03 财务不能访问家属管理")
    void financeCannotReadFamilies() throws Exception {
        apiGet("/api/families", financeToken).andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("P-04 接待员不能登记缴费")
    void receptionistCannotCreatePayment() throws Exception {
        apiPost("/api/payments", receptionistToken, "{}").andExpect(status().isForbidden());
    }

    @Test
    @DisplayName("P-05 员工下拉查询对所有角色开放")
    void staffListIsOpenToAllRoles() throws Exception {
        for (String token : new String[]{adminToken, receptionistToken, financeToken}) {
            apiGet("/api/staff", token).andExpect(status().isOk());
        }
    }

    /** 无需登录即可访问的公开接口：登录与版本信息。 */
    private static final Set<String> PUBLIC_PATHS = Set.of("/api/version");

    @Test
    @DisplayName("P-06 未登录访问任一受保护接口都是 401，不会是 403")
    void anonymousGetsUnauthorizedNotForbidden() throws Exception {
        for (Endpoint endpoint : MATRIX) {
            if (PUBLIC_PATHS.contains(endpoint.path())) {
                continue;
            }
            assertThat(call(endpoint, null).andReturn().getResponse().getStatus())
                    .as("%s %s 未登录应为 401", endpoint.method(), endpoint.path())
                    .isEqualTo(401);
        }
    }

    @Test
    @DisplayName("P-07 公开接口无需登录即可访问")
    void publicEndpointsNeedNoAuth() throws Exception {
        for (String path : PUBLIC_PATHS) {
            assertThat(apiGet(path, null).andReturn().getResponse().getStatus())
                    .as("%s 应为公开接口", path)
                    .isEqualTo(200);
        }
    }
}
