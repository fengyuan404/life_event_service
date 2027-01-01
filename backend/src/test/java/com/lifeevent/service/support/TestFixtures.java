package com.lifeevent.service.support;

import org.springframework.jdbc.core.JdbcTemplate;

import java.time.LocalDate;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * 测试数据工厂：每个用例自建所需数据，不依赖种子数据。
 *
 * <p>所有唯一列（username / id_card / grave_code / area_code / invoice_no）都带自增后缀，
 * 因此同一测试方法内多次调用不会撞唯一约束；测试方法结束后由基类的 {@code @Transactional} 回滚清理。
 */
public class TestFixtures {

    private static final AtomicInteger SEQ = new AtomicInteger();

    private final JdbcTemplate jdbc;

    public TestFixtures(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static int next() {
        return SEQ.incrementAndGet();
    }

    /** 新建一个员工，返回 staff_id。role 取 admin / receptionist / finance。 */
    public Staff staff(String role) {
        return staff("u" + next(), "pwd", role, "active");
    }

    public Staff staff(String username, String password, String role, String status) {
        jdbc.update("insert into staff (username, password_hash, staff_name, gender, phone, role, status, hire_date) "
                        + "values (?,?,?,'男',?,?,?,?)",
                username, password, "测试" + role, "1380000" + next(), role, status, LocalDate.of(2024, 1, 1));
        Integer id = jdbc.queryForObject("select last_insert_id()", Integer.class);
        return new Staff(id, username, password, role);
    }

    /** 停用状态的员工，用于验证登录过滤。 */
    public Staff disabledStaff() {
        return staff("u" + next(), "pwd", "admin", "disabled");
    }

    public int family() {
        jdbc.update("insert into family (family_name, gender, phone, id_card, address) values ('测试家属','女',?,?,'测试地址')",
                "1390000" + next(), "ID" + next());
        return jdbc.queryForObject("select last_insert_id()", Integer.class);
    }

    public int deceased(int familyId) {
        jdbc.update("insert into deceased (family_id, deceased_name, gender, id_card, birth_date, death_date, "
                        + "relation_to_family) values (?, '测试逝者','男',?, '1950-01-01','2024-01-01','父亲')",
                familyId, "ID" + next());
        return jdbc.queryForObject("select last_insert_id()", Integer.class);
    }

    public int graveArea() {
        jdbc.update("insert into grave_area (area_code, area_name, area_size, base_price, status) "
                + "values (?, '测试墓区', 100.00, 5000.00, 'active')", "A" + next());
        return jdbc.queryForObject("select last_insert_id()", Integer.class);
    }

    public int grave(int areaId) {
        return grave(areaId, "empty");
    }

    public int grave(int areaId, String status) {
        jdbc.update("insert into grave (area_id, grave_code, location_desc, grave_size, status, rent_price, max_years) "
                + "values (?, ?, '测试位置', 4.00, ?, 10000.00, 20)", areaId, "G" + next(), status);
        return jdbc.queryForObject("select last_insert_id()", Integer.class);
    }

    public int rent(int familyId, int deceasedId, int graveId, int staffId) {
        return rent(familyId, deceasedId, graveId, staffId, LocalDate.now(), LocalDate.now().plusYears(1), "active");
    }

    public int rent(int familyId, int deceasedId, int graveId, int staffId,
                    LocalDate start, LocalDate expire, String status) {
        jdbc.update("insert into rent_record (family_id, deceased_id, grave_id, staff_id, start_date, expire_date, "
                        + "total_amount, rent_status) values (?,?,?,?,?,?,10000.00,?)",
                familyId, deceasedId, graveId, staffId, start, expire, status);
        return jdbc.queryForObject("select last_insert_id()", Integer.class);
    }

    public int payment(int rentId, int staffId, String invoiceNo) {
        jdbc.update("insert into payment (rent_id, staff_id, pay_type, pay_method, pay_amount, pay_time, invoice_no) "
                + "values (?,?,'租赁费','现金',1000.00,now(),?)", rentId, staffId, invoiceNo);
        return jdbc.queryForObject("select last_insert_id()", Integer.class);
    }

    public int book(int familyId, int graveId, int staffId, String status) {
        jdbc.update("insert into sacrifice_book (family_id, grave_id, staff_id, book_time, visitor_count, checkin_status) "
                + "values (?,?,?,now(),3,?)", familyId, graveId, staffId, status);
        return jdbc.queryForObject("select last_insert_id()", Integer.class);
    }

    public String graveStatus(int graveId) {
        return jdbc.queryForObject("select status from grave where grave_id = ?", String.class, graveId);
    }

    public String bookStatus(int bookId) {
        return jdbc.queryForObject("select checkin_status from sacrifice_book where book_id = ?", String.class, bookId);
    }

    public int count(String sql, Object... args) {
        Integer value = jdbc.queryForObject(sql, Integer.class, args);
        return value == null ? 0 : value;
    }

    /** 员工快照，只需登录相关字段。 */
    public record Staff(int id, String username, String password, String role) {
    }
}
