package com.example.officeagent.repository;

import com.example.officeagent.domain.Models;
import com.example.officeagent.domain.Models.ApprovalView;
import com.example.officeagent.domain.Models.CalendarEventView;
import com.example.officeagent.domain.Models.Dept;
import com.example.officeagent.domain.Models.Employee;
import com.example.officeagent.domain.Models.MonthTrend;
import com.example.officeagent.domain.Models.OfficeTaskView;
import com.example.officeagent.domain.Models.OutboundMessageView;
import com.example.officeagent.domain.Models.Product;
import com.example.officeagent.domain.Models.ProductRank;
import com.example.officeagent.domain.Models.RegionSummary;
import com.example.officeagent.domain.Models.ReportView;
import com.example.officeagent.domain.Models.ArtifactView;
import com.example.officeagent.domain.Models.SessionView;
import com.example.officeagent.domain.StepLog;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Repository
public class OfficeRepository {

    private final JdbcTemplate jdbc;

    public OfficeRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private static final String EMPLOYEE_SELECT = """
            SELECT e.id, e.emp_no, e.name, e.title, e.dept_id, d.name AS dept_name,
                   e.email, e.feishu_open_id, e.phone, e.role_code, e.status
            FROM employee e
            JOIN dept d ON d.id = e.dept_id
            """;

    private static final RowMapper<Employee> EMPLOYEE_MAPPER = (rs, i) -> new Employee(
            rs.getLong("id"),
            rs.getString("emp_no"),
            rs.getString("name"),
            rs.getString("title"),
            rs.getLong("dept_id"),
            rs.getString("dept_name"),
            rs.getString("email"),
            rs.getString("feishu_open_id"),
            rs.getString("phone"),
            rs.getString("role_code"),
            rs.getString("status")
    );

    public long count(String table) {
        try {
            Long c = jdbc.queryForObject("SELECT COUNT(1) FROM " + table, Long.class);
            return c == null ? 0 : c;
        } catch (Exception e) {
            return 0;
        }
    }

    public List<Employee> listEmployees() {
        return listEmployees(false);
    }

    public List<Employee> listEmployees(boolean includeInactive) {
        String sql = EMPLOYEE_SELECT
                + (includeInactive ? "" : " WHERE e.status = 'ACTIVE'")
                + " ORDER BY e.emp_no";
        return jdbc.query(sql, EMPLOYEE_MAPPER);
    }

    public Optional<Employee> findEmployeeById(long id) {
        List<Employee> list = jdbc.query(EMPLOYEE_SELECT + " WHERE e.id = ? LIMIT 1", EMPLOYEE_MAPPER, id);
        return list.stream().findFirst();
    }

    public Optional<Employee> findEmployeeByKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return Optional.empty();
        }
        String key = keyword.trim();
        List<Employee> list = jdbc.query(EMPLOYEE_SELECT + """
                WHERE e.status = 'ACTIVE'
                  AND (e.name = ? OR e.emp_no = ? OR e.email = ? OR e.feishu_open_id = ?
                       OR e.title LIKE ? OR CONCAT(d.name, e.title) LIKE ?)
                ORDER BY CASE
                    WHEN e.name = ? THEN 0
                    WHEN e.title LIKE ? THEN 1
                    ELSE 2 END
                LIMIT 5
                """, EMPLOYEE_MAPPER,
                key, key, key, key,
                "%" + key + "%", "%" + key + "%",
                key, "%" + key + "%");
        if (list.isEmpty()) {
            return Optional.empty();
        }
        if (key.contains("总监") || key.contains("director")) {
            return list.stream().filter(e -> "DIRECTOR".equals(e.roleCode())).findFirst()
                    .or(() -> Optional.of(list.get(0)));
        }
        return Optional.of(list.get(0));
    }

    public List<Employee> listByDeptName(String deptName) {
        return jdbc.query(EMPLOYEE_SELECT + """
                WHERE e.status = 'ACTIVE' AND d.name LIKE ?
                ORDER BY e.emp_no
                """, EMPLOYEE_MAPPER, "%" + deptName + "%");
    }

    public List<Dept> listDepts() {
        return jdbc.query("""
                SELECT id, code, name, parent_id, region FROM dept ORDER BY id
                """, (rs, i) -> new Dept(
                rs.getLong("id"),
                rs.getString("code"),
                rs.getString("name"),
                (Long) rs.getObject("parent_id"),
                rs.getString("region")
        ));
    }

    public Optional<Dept> findDeptById(long id) {
        List<Dept> list = jdbc.query("""
                SELECT id, code, name, parent_id, region FROM dept WHERE id = ?
                """, (rs, i) -> new Dept(
                rs.getLong("id"),
                rs.getString("code"),
                rs.getString("name"),
                (Long) rs.getObject("parent_id"),
                rs.getString("region")
        ), id);
        return list.stream().findFirst();
    }

    public boolean existsEmpNo(String empNo, Long excludeId) {
        if (excludeId == null) {
            Integer c = jdbc.queryForObject("SELECT COUNT(1) FROM employee WHERE emp_no = ?", Integer.class, empNo);
            return c != null && c > 0;
        }
        Integer c = jdbc.queryForObject("SELECT COUNT(1) FROM employee WHERE emp_no = ? AND id <> ?",
                Integer.class, empNo, excludeId);
        return c != null && c > 0;
    }

    public boolean existsEmail(String email, Long excludeId) {
        if (email == null || email.isBlank()) {
            return false;
        }
        if (excludeId == null) {
            Integer c = jdbc.queryForObject("SELECT COUNT(1) FROM employee WHERE email = ?", Integer.class, email);
            return c != null && c > 0;
        }
        Integer c = jdbc.queryForObject("SELECT COUNT(1) FROM employee WHERE email = ? AND id <> ?",
                Integer.class, email, excludeId);
        return c != null && c > 0;
    }

    public boolean existsDeptCode(String code, Long excludeId) {
        if (excludeId == null) {
            Integer c = jdbc.queryForObject("SELECT COUNT(1) FROM dept WHERE code = ?", Integer.class, code);
            return c != null && c > 0;
        }
        Integer c = jdbc.queryForObject("SELECT COUNT(1) FROM dept WHERE code = ? AND id <> ?",
                Integer.class, code, excludeId);
        return c != null && c > 0;
    }

    public long insertEmployee(String empNo, String name, String title, long deptId, String email,
                               String feishuOpenId, String phone, String roleCode, String status) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO employee(emp_no, name, title, dept_id, email, feishu_open_id, phone, role_code, status)
                    VALUES (?,?,?,?,?,?,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, empNo);
            ps.setString(2, name);
            ps.setString(3, title);
            ps.setLong(4, deptId);
            ps.setString(5, email);
            ps.setString(6, feishuOpenId);
            ps.setString(7, phone);
            ps.setString(8, roleCode);
            ps.setString(9, status);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0 : key.longValue();
    }

    public int updateEmployee(long id, String empNo, String name, String title, long deptId, String email,
                              String feishuOpenId, String phone, String roleCode, String status) {
        return jdbc.update("""
                UPDATE employee SET emp_no=?, name=?, title=?, dept_id=?, email=?, feishu_open_id=?,
                                    phone=?, role_code=?, status=?
                WHERE id=?
                """, empNo, name, title, deptId, email, feishuOpenId, phone, roleCode, status, id);
    }

    public int updateEmployeeStatus(long id, String status) {
        return jdbc.update("UPDATE employee SET status=? WHERE id=?", status, id);
    }

    public long insertDept(String code, String name, Long parentId, String region) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO dept(code, name, parent_id, region) VALUES (?,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, code);
            ps.setString(2, name);
            if (parentId == null) {
                ps.setObject(3, null);
            } else {
                ps.setLong(3, parentId);
            }
            ps.setString(4, region);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0 : key.longValue();
    }

    public int updateDept(long id, String code, String name, Long parentId, String region) {
        return jdbc.update("""
                UPDATE dept SET code=?, name=?, parent_id=?, region=? WHERE id=?
                """, code, name, parentId, region, id);
    }

    public int countEmployeesInDept(long deptId) {
        Integer c = jdbc.queryForObject(
                "SELECT COUNT(1) FROM employee WHERE dept_id=? AND status='ACTIVE'", Integer.class, deptId);
        return c == null ? 0 : c;
    }

    public List<Product> listProducts() {
        return jdbc.query("""
                SELECT id, sku, name, category, unit_price FROM product ORDER BY id
                """, (rs, i) -> new Product(
                rs.getLong("id"),
                rs.getString("sku"),
                rs.getString("name"),
                rs.getString("category"),
                rs.getBigDecimal("unit_price")
        ));
    }

    public List<Long> listSalesEmpIdsByRegion(String region) {
        if (region == null || region.isBlank() || "ALL".equalsIgnoreCase(region) || "全国".equals(region)) {
            return jdbc.query("""
                    SELECT e.id
                    FROM employee e
                    WHERE e.status = 'ACTIVE'
                      AND e.role_code IN ('SALES', 'MANAGER', 'DIRECTOR')
                    """, (rs, i) -> rs.getLong(1));
        }
        return jdbc.query("""
                SELECT e.id
                FROM employee e
                JOIN dept d ON d.id = e.dept_id
                WHERE e.status = 'ACTIVE'
                  AND e.role_code IN ('SALES', 'MANAGER', 'DIRECTOR')
                  AND d.region = ?
                """, (rs, i) -> rs.getLong(1), region);
    }

    public void insertSalesOrder(String orderNo, String region, BigDecimal amount, LocalDate date,
                                 long productId, long salesEmpId, String customer, String status) {
        jdbc.update("""
                INSERT INTO sales_order(order_no, region, amount, order_date, product_id, sales_emp_id, customer_name, status)
                VALUES (?,?,?,?,?,?,?,?)
                """, orderNo, region, amount, date, productId, salesEmpId, customer, status);
    }

    public List<RegionSummary> summarizeByRegion(int year, int month, String regionOrAll) {
        return jdbc.query("""
                SELECT region, SUM(amount) AS total_amount, COUNT(1) AS order_cnt
                FROM sales_order
                WHERE YEAR(order_date) = ? AND MONTH(order_date) = ?
                  AND (? = '全国' OR region = ?)
                GROUP BY region
                ORDER BY total_amount DESC
                """, (rs, i) -> new RegionSummary(
                rs.getString("region"),
                rs.getBigDecimal("total_amount"),
                rs.getLong("order_cnt")
        ), year, month, regionOrAll, regionOrAll);
    }

    public BigDecimal sumAmount(int year, int month, String regionOrAll) {
        BigDecimal v = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0)
                FROM sales_order
                WHERE YEAR(order_date) = ? AND MONTH(order_date) = ?
                  AND (? = '全国' OR region = ?)
                """, BigDecimal.class, year, month, regionOrAll, regionOrAll);
        return v == null ? BigDecimal.ZERO : v;
    }

    public List<ProductRank> topProducts(int year, int month, String regionOrAll, int limit) {
        return jdbc.query("""
                SELECT p.name AS product_name, p.category, SUM(s.amount) AS total_amount, COUNT(1) AS order_cnt
                FROM sales_order s
                JOIN product p ON p.id = s.product_id
                WHERE YEAR(s.order_date) = ? AND MONTH(s.order_date) = ?
                  AND (? = '全国' OR s.region = ?)
                GROUP BY p.name, p.category
                ORDER BY total_amount DESC
                LIMIT ?
                """, (rs, i) -> new ProductRank(
                rs.getString("product_name"),
                rs.getString("category"),
                rs.getBigDecimal("total_amount"),
                rs.getLong("order_cnt")
        ), year, month, regionOrAll, regionOrAll, limit);
    }

    public List<MonthTrend> recentTrend(int months) {
        return jdbc.query("""
                SELECT DATE_FORMAT(order_date, '%Y-%m') AS ym,
                       SUM(amount) AS total_amount,
                       COUNT(1) AS order_cnt
                FROM sales_order
                GROUP BY DATE_FORMAT(order_date, '%Y-%m')
                ORDER BY ym DESC
                LIMIT ?
                """, (rs, i) -> new MonthTrend(
                rs.getString("ym"),
                rs.getBigDecimal("total_amount"),
                rs.getLong("order_cnt")
        ), months);
    }

    public BigDecimal ytdAmount(int year) {
        BigDecimal v = jdbc.queryForObject("""
                SELECT COALESCE(SUM(amount), 0) FROM sales_order WHERE YEAR(order_date) = ?
                """, BigDecimal.class, year);
        return v == null ? BigDecimal.ZERO : v;
    }

    public List<CalendarEventView> listEvents(LocalDateTime start, LocalDateTime end) {
        return jdbc.query("""
                SELECT c.id, c.title, c.start_time, c.end_time, e.name AS organizer_name,
                       c.attendees, c.location, c.status
                FROM calendar_event c
                JOIN employee e ON e.id = c.organizer_emp_id
                WHERE c.start_time < ? AND c.end_time > ?
                ORDER BY c.start_time
                """, (rs, i) -> new CalendarEventView(
                rs.getLong("id"),
                rs.getString("title"),
                rs.getTimestamp("start_time").toLocalDateTime(),
                rs.getTimestamp("end_time").toLocalDateTime(),
                rs.getString("organizer_name"),
                rs.getString("attendees"),
                rs.getString("location"),
                rs.getString("status")
        ), Timestamp.valueOf(end), Timestamp.valueOf(start));
    }

    public long insertEvent(String title, LocalDateTime start, LocalDateTime end,
                            long organizerEmpId, String attendees, String location) {
        jdbc.update("""
                INSERT INTO calendar_event(title, start_time, end_time, organizer_emp_id, attendees, location, status)
                VALUES (?,?,?,?,?,?, 'CONFIRMED')
                """, title, Timestamp.valueOf(start), Timestamp.valueOf(end), organizerEmpId, attendees, location);
        Long id = jdbc.queryForObject("SELECT MAX(id) FROM calendar_event", Long.class);
        return id == null ? 0 : id;
    }

    public void saveOutbound(String channel, String receiverRaw, String resolved, String subject,
                             String content, String status, String sessionId, String requestId, boolean mock) {
        jdbc.update("""
                INSERT INTO outbound_message(channel, receiver_raw, receiver_resolved, subject, content,
                                             status, session_id, request_id, mock_flag)
                VALUES (?,?,?,?,?,?,?,?,?)
                """, channel, receiverRaw, resolved, subject, content, status, sessionId, requestId, mock);
    }

    public List<OutboundMessageView> listOutbound(int limit) {
        return jdbc.query("""
                SELECT id, channel, receiver_raw, receiver_resolved, subject, content, status,
                       session_id, mock_flag, created_at
                FROM outbound_message
                ORDER BY id DESC
                LIMIT ?
                """, (rs, i) -> new OutboundMessageView(
                rs.getLong("id"),
                rs.getString("channel"),
                rs.getString("receiver_raw"),
                rs.getString("receiver_resolved"),
                rs.getString("subject"),
                rs.getString("content"),
                rs.getString("status"),
                rs.getString("session_id"),
                rs.getBoolean("mock_flag"),
                rs.getTimestamp("created_at").toLocalDateTime()
        ), limit);
    }

    public void upsertSession(String sessionId, String userEmpNo, String title, String lastTools) {
        int updated = jdbc.update("""
                UPDATE agent_session
                SET message_count = message_count + 1,
                    title = COALESCE(?, title),
                    last_tools = ?,
                    user_emp_no = COALESCE(?, user_emp_no),
                    updated_at = CURRENT_TIMESTAMP
                WHERE session_id = ?
                """, title, lastTools, userEmpNo, sessionId);
        if (updated == 0) {
            jdbc.update("""
                    INSERT INTO agent_session(session_id, user_emp_no, title, message_count, last_tools)
                    VALUES (?,?,?,1,?)
                    """, sessionId, userEmpNo, title, lastTools);
        }
    }

    public void saveToolSteps(String sessionId, String requestId, List<StepLog> steps) {
        int idx = 1;
        for (StepLog step : steps) {
            jdbc.update("""
                    INSERT INTO tool_step_log(session_id, request_id, step_index, tool_name, params_summary, duration_ms, success)
                    VALUES (?,?,?,?,?,?,?)
                    """, sessionId, requestId, idx++,                     step.getToolName(), step.getParamsSummary(),
                    step.getDurationMs(), step.isSuccess());
        }
    }

    public void saveMessage(String sessionId, String requestId, String role, String content) {
        jdbc.update("""
                INSERT INTO agent_message_log(session_id, request_id, role, content)
                VALUES (?,?,?,?)
                """, sessionId, requestId, role, content);
    }

    public List<SessionView> listSessions(int limit) {
        return jdbc.query("""
                SELECT session_id, user_emp_no, title, message_count, last_tools, updated_at
                FROM agent_session
                ORDER BY updated_at DESC
                LIMIT ?
                """, (rs, i) -> new SessionView(
                rs.getString("session_id"),
                rs.getString("user_emp_no"),
                rs.getString("title"),
                rs.getInt("message_count"),
                rs.getString("last_tools"),
                rs.getTimestamp("updated_at").toLocalDateTime()
        ), limit);
    }

    /** 按工号列出会话；empNo 为空则退回全量。 */
    public List<SessionView> listSessionsByUser(String empNo, int limit) {
        if (empNo == null || empNo.isBlank()) {
            return listSessions(limit);
        }
        return jdbc.query("""
                SELECT session_id, user_emp_no, title, message_count, last_tools, updated_at
                FROM agent_session
                WHERE user_emp_no = ?
                ORDER BY updated_at DESC
                LIMIT ?
                """, (rs, i) -> new SessionView(
                rs.getString("session_id"),
                rs.getString("user_emp_no"),
                rs.getString("title"),
                rs.getInt("message_count"),
                rs.getString("last_tools"),
                rs.getTimestamp("updated_at").toLocalDateTime()
        ), empNo.trim(), limit);
    }

    public Map<String, Long> toolUsageStats() {
        Map<String, Long> map = new HashMap<>();
        jdbc.query("""
                SELECT tool_name, COUNT(1) AS cnt
                FROM tool_step_log
                GROUP BY tool_name
                ORDER BY cnt DESC
                """, rs -> {
            map.put(rs.getString("tool_name"), rs.getLong("cnt"));
        });
        return map;
    }

    public List<Map<String, Object>> recentToolSteps(int limit) {
        return jdbc.queryForList("""
                SELECT session_id, request_id, step_index, tool_name, params_summary, duration_ms, success, created_at
                FROM tool_step_log
                ORDER BY id DESC
                LIMIT ?
                """, limit);
    }

    public Optional<Employee> findEmployeeByEmpNo(String empNo) {
        if (empNo == null || empNo.isBlank()) {
            return Optional.empty();
        }
        List<Employee> list = jdbc.query(EMPLOYEE_SELECT + """
                WHERE e.status = 'ACTIVE' AND e.emp_no = ?
                LIMIT 1
                """, EMPLOYEE_MAPPER, empNo.trim());
        return list.stream().findFirst();
    }

    public long countByStatus(String table, String statusColumn, String status) {
        try {
            Long c = jdbc.queryForObject(
                    "SELECT COUNT(1) FROM " + table + " WHERE " + statusColumn + " = ?",
                    Long.class, status);
            return c == null ? 0 : c;
        } catch (Exception e) {
            return 0;
        }
    }

    public long insertOfficeTask(String title, String description, String assigneeEmpNo,
                                 String creatorEmpNo, String priority, LocalDate dueDate,
                                 String sessionId, String requestId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO office_task(title, description, assignee_emp_no, creator_emp_no,
                                            priority, status, due_date, session_id, request_id)
                    VALUES (?,?,?,?,?,'OPEN',?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, title);
            ps.setString(2, description);
            ps.setString(3, assigneeEmpNo);
            ps.setString(4, creatorEmpNo);
            ps.setString(5, priority == null || priority.isBlank() ? "MEDIUM" : priority.toUpperCase());
            if (dueDate == null) {
                ps.setDate(6, null);
            } else {
                ps.setDate(6, Date.valueOf(dueDate));
            }
            ps.setString(7, sessionId);
            ps.setString(8, requestId);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0 : key.longValue();
    }

    public List<OfficeTaskView> listOfficeTasks(String assigneeEmpNo, String status, int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT t.id, t.title, t.description, t.assignee_emp_no, e.name AS assignee_name,
                       t.creator_emp_no, t.priority, t.status, t.due_date, t.created_at
                FROM office_task t
                LEFT JOIN employee e ON e.emp_no = t.assignee_emp_no
                WHERE 1=1
                """);
        java.util.ArrayList<Object> args = new java.util.ArrayList<>();
        if (assigneeEmpNo != null && !assigneeEmpNo.isBlank()) {
            sql.append(" AND t.assignee_emp_no = ?");
            args.add(assigneeEmpNo.trim());
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            sql.append(" AND t.status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY t.id DESC LIMIT ?");
        args.add(limit);
        return jdbc.query(sql.toString(), (rs, i) -> new OfficeTaskView(
                rs.getLong("id"),
                rs.getString("title"),
                rs.getString("description"),
                rs.getString("assignee_emp_no"),
                rs.getString("assignee_name"),
                rs.getString("creator_emp_no"),
                rs.getString("priority"),
                rs.getString("status"),
                rs.getDate("due_date") == null ? null : rs.getDate("due_date").toLocalDate(),
                rs.getTimestamp("created_at").toLocalDateTime()
        ), args.toArray());
    }

    public boolean updateOfficeTaskStatus(long taskId, String status) {
        int n = jdbc.update("""
                UPDATE office_task SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?
                """, status.toUpperCase(), taskId);
        return n > 0;
    }

    public long insertApproval(String bizType, String title, BigDecimal amount, String detail,
                               String applicantEmpNo, String approverEmpNo,
                               String sessionId, String requestId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO approval_request(biz_type, title, amount, detail, applicant_emp_no,
                                                 approver_emp_no, status, session_id, request_id)
                    VALUES (?,?,?,?,?,?,'PENDING',?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, bizType);
            ps.setString(2, title);
            if (amount == null) {
                ps.setBigDecimal(3, null);
            } else {
                ps.setBigDecimal(3, amount);
            }
            ps.setString(4, detail);
            ps.setString(5, applicantEmpNo);
            ps.setString(6, approverEmpNo);
            ps.setString(7, sessionId);
            ps.setString(8, requestId);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0 : key.longValue();
    }

    public List<ApprovalView> listApprovals(String status, int limit) {
        StringBuilder sql = new StringBuilder("""
                SELECT a.id, a.biz_type, a.title, a.amount, a.detail,
                       a.applicant_emp_no, ea.name AS applicant_name,
                       a.approver_emp_no, er.name AS approver_name,
                       a.status, a.created_at
                FROM approval_request a
                LEFT JOIN employee ea ON ea.emp_no = a.applicant_emp_no
                LEFT JOIN employee er ON er.emp_no = a.approver_emp_no
                WHERE 1=1
                """);
        java.util.ArrayList<Object> args = new java.util.ArrayList<>();
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            sql.append(" AND a.status = ?");
            args.add(status.trim().toUpperCase());
        }
        sql.append(" ORDER BY a.id DESC LIMIT ?");
        args.add(limit);
        return jdbc.query(sql.toString(), (rs, i) -> new ApprovalView(
                rs.getLong("id"),
                rs.getString("biz_type"),
                rs.getString("title"),
                rs.getBigDecimal("amount"),
                rs.getString("detail"),
                rs.getString("applicant_emp_no"),
                rs.getString("applicant_name"),
                rs.getString("approver_emp_no"),
                rs.getString("approver_name"),
                rs.getString("status"),
                rs.getTimestamp("created_at").toLocalDateTime()
        ), args.toArray());
    }

    public boolean updateApprovalStatus(long id, String status) {
        int n = jdbc.update("""
                UPDATE approval_request SET status = ?, updated_at = CURRENT_TIMESTAMP WHERE id = ?
                """, status.toUpperCase(), id);
        return n > 0;
    }

    public Optional<ApprovalView> findApproval(long id) {
        List<ApprovalView> list = jdbc.query("""
                SELECT a.id, a.biz_type, a.title, a.amount, a.detail,
                       a.applicant_emp_no, ea.name AS applicant_name,
                       a.approver_emp_no, er.name AS approver_name,
                       a.status, a.created_at
                FROM approval_request a
                LEFT JOIN employee ea ON ea.emp_no = a.applicant_emp_no
                LEFT JOIN employee er ON er.emp_no = a.approver_emp_no
                WHERE a.id = ?
                """, (rs, i) -> new ApprovalView(
                rs.getLong("id"),
                rs.getString("biz_type"),
                rs.getString("title"),
                rs.getBigDecimal("amount"),
                rs.getString("detail"),
                rs.getString("applicant_emp_no"),
                rs.getString("applicant_name"),
                rs.getString("approver_emp_no"),
                rs.getString("approver_name"),
                rs.getString("status"),
                rs.getTimestamp("created_at").toLocalDateTime()
        ), id);
        return list.stream().findFirst();
    }

    public long insertReport(String reportNo, String title, String reportType, String periodMonth,
                             String region, String contentMd, String creatorEmpNo,
                             String sessionId, String requestId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO generated_report(report_no, title, report_type, period_month, region,
                                                 content_md, creator_emp_no, session_id, request_id)
                    VALUES (?,?,?,?,?,?,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, reportNo);
            ps.setString(2, title);
            ps.setString(3, reportType);
            ps.setString(4, periodMonth);
            ps.setString(5, region);
            ps.setString(6, contentMd);
            ps.setString(7, creatorEmpNo);
            ps.setString(8, sessionId);
            ps.setString(9, requestId);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0 : key.longValue();
    }

    public List<ReportView> listReports(int limit) {
        return jdbc.query("""
                SELECT id, report_no, title, report_type, period_month, region, content_md,
                       creator_emp_no, created_at
                FROM generated_report
                ORDER BY id DESC
                LIMIT ?
                """, (rs, i) -> new ReportView(
                rs.getLong("id"),
                rs.getString("report_no"),
                rs.getString("title"),
                rs.getString("report_type"),
                rs.getString("period_month"),
                rs.getString("region"),
                rs.getString("content_md"),
                rs.getString("creator_emp_no"),
                rs.getTimestamp("created_at").toLocalDateTime()
        ), limit);
    }

    public Optional<ReportView> findReportByNo(String reportNo) {
        List<ReportView> list = jdbc.query("""
                SELECT id, report_no, title, report_type, period_month, region, content_md,
                       creator_emp_no, created_at
                FROM generated_report
                WHERE report_no = ?
                """, (rs, i) -> new ReportView(
                rs.getLong("id"),
                rs.getString("report_no"),
                rs.getString("title"),
                rs.getString("report_type"),
                rs.getString("period_month"),
                rs.getString("region"),
                rs.getString("content_md"),
                rs.getString("creator_emp_no"),
                rs.getTimestamp("created_at").toLocalDateTime()
        ), reportNo);
        return list.stream().findFirst();
    }

    public void insertNotification(String userEmpNo, String type, String title, String body,
                                   String refType, String refId) {
        jdbc.update("""
                INSERT INTO notification(user_emp_no, type, title, body, read_flag, ref_type, ref_id)
                VALUES (?,?,?,?,0,?,?)
                """, userEmpNo, type, title, body, refType, refId);
    }

    public List<Models.NotificationView> listNotifications(String userEmpNo, boolean unreadOnly, int limit) {
        String sql = """
                SELECT id, user_emp_no, type, title, body, read_flag, ref_type, ref_id, created_at
                FROM notification
                WHERE user_emp_no = ?
                """ + (unreadOnly ? " AND read_flag = 0" : "") + """
                 ORDER BY id DESC LIMIT ?
                """;
        return jdbc.query(sql, (rs, i) -> new Models.NotificationView(
                rs.getLong("id"),
                rs.getString("user_emp_no"),
                rs.getString("type"),
                rs.getString("title"),
                rs.getString("body"),
                rs.getBoolean("read_flag"),
                rs.getString("ref_type"),
                rs.getString("ref_id"),
                rs.getTimestamp("created_at").toLocalDateTime()
        ), userEmpNo, limit);
    }

    public boolean markNotificationRead(long id, String userEmpNo) {
        return jdbc.update("UPDATE notification SET read_flag = 1 WHERE id = ? AND user_emp_no = ?",
                id, userEmpNo) > 0;
    }

    public long countUnreadNotifications(String userEmpNo) {
        Long c = jdbc.queryForObject(
                "SELECT COUNT(1) FROM notification WHERE user_emp_no = ? AND read_flag = 0",
                Long.class, userEmpNo);
        return c == null ? 0 : c;
    }

    public void upsertKnowledgeDoc(String docKey, String title, String contentMd,
                                   String sourceType, String uploadedBy) {
        int n = jdbc.update("""
                UPDATE knowledge_doc SET title = ?, content_md = ?, status = 'ACTIVE',
                       uploaded_by = ?, updated_at = CURRENT_TIMESTAMP
                WHERE doc_key = ?
                """, title, contentMd, uploadedBy, docKey);
        if (n == 0) {
            jdbc.update("""
                    INSERT INTO knowledge_doc(doc_key, title, content_md, source_type, status, uploaded_by)
                    VALUES (?,?,?,?, 'ACTIVE', ?)
                    """, docKey, title, contentMd, sourceType, uploadedBy);
        }
    }

    public List<Models.KnowledgeDocView> listKnowledgeDocs(int limit) {
        return jdbc.query("""
                SELECT id, doc_key, title, source_type, status, uploaded_by, updated_at
                FROM knowledge_doc
                WHERE status = 'ACTIVE'
                ORDER BY updated_at DESC
                LIMIT ?
                """, (rs, i) -> new Models.KnowledgeDocView(
                rs.getLong("id"),
                rs.getString("doc_key"),
                rs.getString("title"),
                rs.getString("source_type"),
                rs.getString("status"),
                rs.getString("uploaded_by"),
                rs.getTimestamp("updated_at").toLocalDateTime()
        ), limit);
    }

    public List<Map<String, Object>> listActiveKnowledgeContents() {
        try {
            return jdbc.queryForList("""
                    SELECT doc_key, title, content_md FROM knowledge_doc WHERE status = 'ACTIVE'
                    """);
        } catch (Exception e) {
            return List.of();
        }
    }

    public boolean deactivateKnowledgeDoc(String docKey) {
        return jdbc.update("UPDATE knowledge_doc SET status = 'INACTIVE' WHERE doc_key = ?", docKey) > 0;
    }

    public Optional<String> findKnowledgeContent(String docKey) {
        List<String> list = jdbc.query("""
                SELECT content_md FROM knowledge_doc WHERE doc_key = ? AND status = 'ACTIVE'
                """, (rs, i) -> rs.getString(1), docKey);
        return list.stream().findFirst();
    }

    public List<Map<String, Object>> listMessagesBySession(String sessionId, int limit) {
        int capped = Math.min(Math.max(limit, 1), 500);
        return jdbc.queryForList("""
                SELECT session_id, request_id, role, content, created_at FROM (
                    SELECT session_id, request_id, role, content, created_at, id
                    FROM agent_message_log
                    WHERE session_id = ?
                    ORDER BY id DESC
                    LIMIT ?
                ) recent
                ORDER BY id ASC
                """, sessionId, capped);
    }

    public void updateEventFeishuId(long eventId, String feishuEventId) {
        try {
            jdbc.update("UPDATE calendar_event SET feishu_event_id = ? WHERE id = ?", feishuEventId, eventId);
        } catch (Exception ignored) {
            // 旧库未加列时忽略
        }
    }

    public List<Map<String, Object>> exportAuditRows(int limit) {
        return jdbc.queryForList("""
                SELECT * FROM (
                    SELECT 'TOOL' AS kind, session_id, request_id, tool_name AS name,
                           params_summary AS detail, created_at
                    FROM tool_step_log
                    UNION ALL
                    SELECT 'MSG' AS kind, session_id, request_id, role AS name,
                           LEFT(content, 200) AS detail, created_at
                    FROM agent_message_log
                    UNION ALL
                    SELECT 'OUTBOUND' AS kind, session_id, request_id, channel AS name,
                           CONCAT(IFNULL(receiver_resolved,''), ' | ', IFNULL(status,'')) AS detail, created_at
                    FROM outbound_message
                ) audit_export
                ORDER BY created_at DESC
                LIMIT ?
                """, limit);
    }

    public long insertArtifact(String artifactNo, String kind, String title, String fileName,
                               String mimeType, String relPath, String sourceReportNo, String metaJson,
                               String creatorEmpNo, String sessionId, String requestId) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbc.update(con -> {
            PreparedStatement ps = con.prepareStatement("""
                    INSERT INTO generated_artifact(artifact_no, kind, title, file_name, mime_type, rel_path,
                                                   source_report_no, meta_json, creator_emp_no, session_id, request_id)
                    VALUES (?,?,?,?,?,?,?,?,?,?,?)
                    """, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, artifactNo);
            ps.setString(2, kind);
            ps.setString(3, title);
            ps.setString(4, fileName);
            ps.setString(5, mimeType);
            ps.setString(6, relPath);
            ps.setString(7, sourceReportNo);
            ps.setString(8, metaJson);
            ps.setString(9, creatorEmpNo);
            ps.setString(10, sessionId);
            ps.setString(11, requestId);
            return ps;
        }, keyHolder);
        Number key = keyHolder.getKey();
        return key == null ? 0 : key.longValue();
    }

    public Optional<ArtifactView> findArtifactByNo(String artifactNo) {
        List<ArtifactView> list = jdbc.query("""
                SELECT id, artifact_no, kind, title, file_name, mime_type, rel_path,
                       source_report_no, meta_json, creator_emp_no, created_at
                FROM generated_artifact WHERE artifact_no = ?
                """, (rs, i) -> mapArtifact(rs), artifactNo);
        return list.stream().findFirst();
    }

    public List<ArtifactView> listArtifacts(int limit) {
        return jdbc.query("""
                SELECT id, artifact_no, kind, title, file_name, mime_type, rel_path,
                       source_report_no, meta_json, creator_emp_no, created_at
                FROM generated_artifact
                ORDER BY id DESC
                LIMIT ?
                """, (rs, i) -> mapArtifact(rs), limit);
    }

    private ArtifactView mapArtifact(ResultSet rs) throws SQLException {
        return new ArtifactView(
                rs.getLong("id"),
                rs.getString("artifact_no"),
                rs.getString("kind"),
                rs.getString("title"),
                rs.getString("file_name"),
                rs.getString("mime_type"),
                rs.getString("rel_path"),
                rs.getString("source_report_no"),
                rs.getString("meta_json"),
                rs.getString("creator_emp_no"),
                rs.getTimestamp("created_at").toLocalDateTime()
        );
    }

    public long countOrdersByStatusLike(int year, int month, String status) {
        Long n = jdbc.queryForObject("""
                SELECT COUNT(1) FROM sales_order
                WHERE YEAR(order_date) = ? AND MONTH(order_date) = ? AND status = ?
                """, Long.class, year, month, status);
        return n == null ? 0 : n;
    }

    /** 上月有单、本月无单的客户（流失预警） */
    public List<String> findChurningCustomers(int curYear, int curMonth, int prevYear, int prevMonth, int limit) {
        return jdbc.query("""
                SELECT prev.customer_name
                FROM (
                    SELECT customer_name, SUM(amount) amt
                    FROM sales_order
                    WHERE YEAR(order_date) = ? AND MONTH(order_date) = ?
                      AND customer_name IS NOT NULL AND customer_name <> ''
                    GROUP BY customer_name
                    ORDER BY amt DESC
                    LIMIT 20
                ) prev
                LEFT JOIN (
                    SELECT DISTINCT customer_name
                    FROM sales_order
                    WHERE YEAR(order_date) = ? AND MONTH(order_date) = ?
                      AND customer_name IS NOT NULL
                ) cur ON cur.customer_name = prev.customer_name
                WHERE cur.customer_name IS NULL
                ORDER BY prev.amt DESC
                LIMIT ?
                """, (rs, i) -> rs.getString(1), prevYear, prevMonth, curYear, curMonth, limit);
    }

    public List<Map<String, Object>> listAuditByRequestId(String requestId) {
        return jdbc.queryForList("""
                SELECT * FROM (
                    SELECT 'TOOL' AS kind, session_id, request_id, tool_name AS name,
                           params_summary AS detail, duration_ms, success, created_at
                    FROM tool_step_log WHERE request_id = ?
                    UNION ALL
                    SELECT 'MSG' AS kind, session_id, request_id, role AS name,
                           LEFT(content, 500) AS detail, NULL, NULL, created_at
                    FROM agent_message_log WHERE request_id = ?
                    UNION ALL
                    SELECT 'OUTBOUND' AS kind, session_id, request_id, channel AS name,
                           CONCAT(IFNULL(receiver_resolved,''), ' | ', IFNULL(subject,''), ' | ', IFNULL(status,'')) AS detail,
                           NULL, NULL, created_at
                    FROM outbound_message WHERE request_id = ?
                    UNION ALL
                    SELECT 'ARTIFACT' AS kind, session_id, request_id, kind AS name,
                           CONCAT(artifact_no, ' | ', title) AS detail, NULL, NULL, created_at
                    FROM generated_artifact WHERE request_id = ?
                ) t
                ORDER BY created_at ASC
                """, requestId, requestId, requestId, requestId);
    }

    public List<Map<String, Object>> regionHeatmap(int year, int month) {
        return jdbc.queryForList("""
                SELECT region, SUM(amount) AS total_amount, COUNT(1) AS order_cnt
                FROM sales_order
                WHERE YEAR(order_date) = ? AND MONTH(order_date) = ?
                GROUP BY region
                ORDER BY total_amount DESC
                """, year, month);
    }

    public List<Map<String, Object>> recentToolWaterfall(int limit) {
        return jdbc.queryForList("""
                SELECT session_id, request_id, tool_name, params_summary, duration_ms, success, created_at
                FROM tool_step_log
                ORDER BY id DESC
                LIMIT ?
                """, limit);
    }

    public List<Map<String, Object>> topCustomers(int year, int month, int limit) {
        return jdbc.queryForList("""
                SELECT customer_name, SUM(amount) AS total_amount, COUNT(1) AS order_cnt
                FROM sales_order
                WHERE YEAR(order_date) = ? AND MONTH(order_date) = ?
                  AND customer_name IS NOT NULL AND customer_name <> ''
                GROUP BY customer_name
                ORDER BY total_amount DESC
                LIMIT ?
                """, year, month, limit);
    }
}
