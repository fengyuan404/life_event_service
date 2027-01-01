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
 * S 组：祭扫预约（黑盒，状态转换法）。
 * 状态机：booked --核销--> checked_in；booked --取消--> cancelled；checked_in 不可核销、不可取消。
 */
@DisplayName("S 祭扫预约状态机")
class SacrificeBookTest extends AbstractIntegrationTest {

    private String token;
    private int staffId;
    private int familyId;
    private int graveId;

    @BeforeEach
    void setUp() throws Exception {
        token = loginToken(fixtures.staff("receptionist"));
        staffId = fixtures.count("select min(staff_id) from staff");
        familyId = fixtures.family();
        graveId = fixtures.grave(fixtures.graveArea());
    }

    private Map<String, Object> bookBody(int visitorCount) {
        Map<String, Object> body = new HashMap<>();
        body.put("familyId", familyId);
        body.put("graveId", graveId);
        body.put("staffId", staffId);
        body.put("bookTime", "2026-04-05T09:00:00");
        body.put("visitorCount", visitorCount);
        return body;
    }

    private ResultActions createBook(int visitorCount) throws Exception {
        return apiPost("/api/sacrifice-books", token, bookBody(visitorCount));
    }

    @Test
    @DisplayName("S-01 新建预约默认状态为 booked")
    void createBookDefaultsToBooked() throws Exception {
        assertCode(createBook(3).andExpect(status().isOk()), 0);

        assertThat(fixtures.count("select count(*) from sacrifice_book where checkin_status='booked'")).isEqualTo(1);
    }

    @Test
    @DisplayName("S-02 到场人数为 0 被拒绝（边界：必须 > 0）")
    void zeroVisitorsIsRejected() throws Exception {
        var result = createBook(0).andExpect(status().isBadRequest());
        assertThat(json(result).path("code").asInt()).isEqualTo(400);
    }

    @Test
    @DisplayName("S-03 到场人数为负被拒绝")
    void negativeVisitorsIsRejected() throws Exception {
        createBook(-1).andExpect(status().isBadRequest());
    }

    @Test
    @DisplayName("S-04 预约人 1 人可以通过（另一侧边界）")
    void oneVisitorSucceeds() throws Exception {
        assertCode(createBook(1).andExpect(status().isOk()), 0);
    }

    @Test
    @DisplayName("S-05 booked --核销--> checked_in，并写入核销时间")
    void bookedCanCheckin() throws Exception {
        int bookId = fixtures.book(familyId, graveId, staffId, "booked");

        assertCode(apiPut("/api/sacrifice-books/" + bookId + "/checkin", token, null)
                .andExpect(status().isOk()), 0);

        assertThat(fixtures.bookStatus(bookId)).isEqualTo("checked_in");
        assertThat(fixtures.count("select count(*) from sacrifice_book where book_id=? and checkin_time is not null", bookId))
                .isEqualTo(1);
    }

    @Test
    @DisplayName("S-06 checked_in --再次核销--> 被拒绝")
    void checkedInCannotCheckinAgain() throws Exception {
        int bookId = fixtures.book(familyId, graveId, staffId, "checked_in");

        var result = apiPut("/api/sacrifice-books/" + bookId + "/checkin", token, null)
                .andExpect(status().isBadRequest());
        assertThat(json(result).path("message").asText()).isEqualTo("只有待预约状态可以核销");
    }

    @Test
    @DisplayName("S-07 checked_in --取消--> 被拒绝")
    void checkedInCannotCancel() throws Exception {
        int bookId = fixtures.book(familyId, graveId, staffId, "checked_in");

        var result = apiPut("/api/sacrifice-books/" + bookId + "/cancel", token, null)
                .andExpect(status().isBadRequest());
        assertThat(json(result).path("message").asText()).isEqualTo("已核销预约不能取消");
        assertThat(fixtures.bookStatus(bookId)).isEqualTo("checked_in");
    }

    @Test
    @DisplayName("S-08 cancelled --核销--> 被拒绝")
    void cancelledCannotCheckin() throws Exception {
        int bookId = fixtures.book(familyId, graveId, staffId, "cancelled");

        apiPut("/api/sacrifice-books/" + bookId + "/checkin", token, null)
                .andExpect(status().isBadRequest());
        assertThat(fixtures.bookStatus(bookId)).isEqualTo("cancelled");
    }

    @Test
    @DisplayName("S-09 booked --取消--> cancelled")
    void bookedCanCancel() throws Exception {
        int bookId = fixtures.book(familyId, graveId, staffId, "booked");

        assertCode(apiPut("/api/sacrifice-books/" + bookId + "/cancel", token, null)
                .andExpect(status().isOk()), 0);
        assertThat(fixtures.bookStatus(bookId)).isEqualTo("cancelled");
    }

    @Test
    @DisplayName("S-10 家属 / 墓穴 / 员工任一不存在返回 400")
    void missingRelationsAreRejected() throws Exception {
        Map<String, Object> noFamily = bookBody(2);
        noFamily.put("familyId", 999999);
        assertThat(json(apiPost("/api/sacrifice-books", token, noFamily).andExpect(status().isBadRequest()))
                .path("message").asText()).isEqualTo("家属不存在");

        Map<String, Object> noGrave = bookBody(2);
        noGrave.put("graveId", 999999);
        assertThat(json(apiPost("/api/sacrifice-books", token, noGrave).andExpect(status().isBadRequest()))
                .path("message").asText()).isEqualTo("墓穴不存在");

        Map<String, Object> noStaff = bookBody(2);
        noStaff.put("staffId", 999999);
        assertThat(json(apiPost("/api/sacrifice-books", token, noStaff).andExpect(status().isBadRequest()))
                .path("message").asText()).isEqualTo("登记员工不存在");
    }

    @Test
    @DisplayName("S-11 核销不存在的预约返回 400")
    void checkinUnknownBookIsRejected() throws Exception {
        var result = apiPut("/api/sacrifice-books/999999/checkin", token, null)
                .andExpect(status().isBadRequest());
        assertThat(json(result).path("message").asText()).isEqualTo("预约不存在");
    }
}
