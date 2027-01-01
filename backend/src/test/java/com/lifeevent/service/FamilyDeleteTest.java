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
 * F 组：家属删除（黑盒，场景法）。
 * 规则：已有逝者档案的家属不能物理删除，避免破坏外键历史数据。
 */
@DisplayName("F 家属删除")
class FamilyDeleteTest extends AbstractIntegrationTest {

    private String token;

    @BeforeEach
    void setUp() throws Exception {
        token = loginToken(fixtures.staff("receptionist"));
    }

    private Map<String, Object> familyBody(String name) {
        Map<String, Object> body = new HashMap<>();
        body.put("familyName", name);
        body.put("gender", "女");
        body.put("phone", "1370000" + System.nanoTime() % 10000);
        body.put("idCard", "FID" + System.nanoTime());
        body.put("address", "测试地址");
        return body;
    }

    @Test
    @DisplayName("F-01 已有逝者档案的家属不能删除，且返回可读原因")
    void familyWithDeceasedCannotBeDeleted() throws Exception {
        int familyId = fixtures.family();
        fixtures.deceased(familyId);

        var result = apiDelete("/api/families/" + familyId, token).andExpect(status().isBadRequest());
        assertThat(json(result).path("message").asText()).isEqualTo("该家属已有逝者档案，不能物理删除");
        assertThat(fixtures.count("select count(*) from family where family_id=?", familyId)).isEqualTo(1);
    }

    @Test
    @DisplayName("F-02 无关联逝者的家属可以删除")
    void familyWithoutDeceasedCanBeDeleted() throws Exception {
        int familyId = fixtures.family();

        assertCode(apiDelete("/api/families/" + familyId, token).andExpect(status().isOk()), 0);
        assertThat(fixtures.count("select count(*) from family where family_id=?", familyId)).isZero();
    }

    @Test
    @DisplayName("F-03 新增家属后列表能查到（写读闭环，走真实 HTTP）")
    void createdFamilyIsVisibleInList() throws Exception {
        String name = "家属" + System.nanoTime();

        assertCode(apiPost("/api/families", token, familyBody(name)).andExpect(status().isOk()), 0);

        var data = json(apiGet("/api/families?keyword=" + name, token).andExpect(status().isOk())).path("data");
        assertThat(data.path("total").asInt()).isEqualTo(1);
        assertThat(data.path("records").get(0).path("familyName").asText()).isEqualTo(name);
    }
}
