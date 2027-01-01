package com.lifeevent.service.support;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

/**
 * 集成测试基类（黑盒入口：HTTP 请求进，HTTP 响应 + 数据库状态出）。
 *
 * <p>约定：
 * <ul>
 *   <li>数据库指向 {@link TestDatabase} 重建的独立测试库，绝不触碰演示库 life_event_service；</li>
 *   <li>类级 {@code @Transactional}，每个测试方法结束后自动回滚，测试之间互不污染；</li>
 *   <li>{@code webEnvironment = MOCK} 下 MockMvc 与服务端同线程，因此回滚对写入同样生效；</li>
 *   <li>数据一律由 {@link #fixtures} 自建，不依赖种子数据。</li>
 * </ul>
 */
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
public abstract class AbstractIntegrationTest {

    protected static final String AUTH_HEADER = "X-Auth-Token";

    @Autowired
    protected MockMvc mockMvc;

    @Autowired
    protected ObjectMapper objectMapper;

    @Autowired
    protected JdbcTemplate jdbcTemplate;

    protected TestFixtures fixtures;

    @BeforeEach
    void initFixtures() {
        fixtures = new TestFixtures(jdbcTemplate);
    }

    @DynamicPropertySource
    static void datasourceProperties(DynamicPropertyRegistry registry) {
        TestDatabase.ensureReady();
        registry.add("spring.datasource.url", TestDatabase::jdbcUrl);
        registry.add("spring.datasource.username", TestDatabase::username);
        registry.add("spring.datasource.password", TestDatabase::password);
    }

    // ---------- 请求辅助 ----------

    protected ResultActions login(String username, String password) throws Exception {
        return mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new Credential(username, password))));
    }

    /** 登录并返回 token；token 为 null 表示登录失败。 */
    protected String loginToken(String username, String password) throws Exception {
        return json(login(username, password)).path("data").path("token").asText(null);
    }

    protected String loginToken(TestFixtures.Staff staff) throws Exception {
        String token = loginToken(staff.username(), staff.password());
        assertThat(token).as("员工 %s 登录应成功", staff.username()).isNotNull();
        return token;
    }

    protected ResultActions apiGet(String path, String token) throws Exception {
        return perform(get(path), token);
    }

    /** 带查询参数的 GET：参数由 MockMvc 负责编码，禁止在 path 里手写 %XX。 */
    protected ResultActions apiGet(String path, String token, java.util.Map<String, String> params) throws Exception {
        MockHttpServletRequestBuilder builder = get(path);
        params.forEach(builder::param);
        return perform(builder, token);
    }

    protected ResultActions apiPost(String path, String token, Object body) throws Exception {
        return perform(post(path), token, body);
    }

    protected ResultActions apiPut(String path, String token, Object body) throws Exception {
        return perform(put(path), token, body);
    }

    protected ResultActions apiDelete(String path, String token) throws Exception {
        return perform(delete(path), token);
    }

    private ResultActions perform(MockHttpServletRequestBuilder builder, String token) throws Exception {
        return perform(builder, token, null);
    }

    private ResultActions perform(MockHttpServletRequestBuilder builder, String token, Object body) throws Exception {
        if (token != null) {
            builder.header(AUTH_HEADER, token);
        }
        if (body != null) {
            builder.contentType(MediaType.APPLICATION_JSON)
                    .content(body instanceof String text ? text : objectMapper.writeValueAsString(body));
        }
        return mockMvc.perform(builder);
    }

    // ---------- 断言辅助 ----------

    /** 解析响应体为 JSON 树。 */
    protected JsonNode json(ResultActions actions) throws Exception {
        String text = actions.andReturn().getResponse().getContentAsString(StandardCharsets.UTF_8);
        return text.isEmpty() ? objectMapper.createObjectNode() : objectMapper.readTree(text);
    }

    /** 断言统一响应包裹中的业务码（0 = 成功）。 */
    protected void assertCode(ResultActions actions, int expectedCode) throws Exception {
        JsonNode body = json(actions);
        assertThat(body.path("code").asInt()).as("响应业务码，响应体=%s", body).isEqualTo(expectedCode);
        assertThat(body.has("message")).as("响应体必须包含 message").isTrue();
    }

    private record Credential(String username, String password) {
    }
}
