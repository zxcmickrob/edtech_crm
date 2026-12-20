package edtech.dao;

import edtech.config.DbConfig;
import edtech.model.Payment;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class PaymentDao {

    public Payment create(Payment p) throws SQLException {
        String sql = "INSERT INTO payments (lesson_id, amount, receipt_path, status) VALUES (?, ?, ?, 'PENDING')";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, p.getLessonId());
            ps.setBigDecimal(2, p.getAmount());
            ps.setString(3, p.getReceiptPath());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    p.setId(keys.getLong(1));
                }
            }
        }
        p.setStatus("PENDING");
        return p;
    }

    public Payment findById(Long id) throws SQLException {
        String sql = "SELECT * FROM payments WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return null;
                Payment p = new Payment();
                p.setId(rs.getLong("id"));
                p.setLessonId(rs.getLong("lesson_id"));
                p.setAmount(rs.getBigDecimal("amount"));
                p.setReceiptPath(rs.getString("receipt_path"));
                p.setStatus(rs.getString("status"));
                p.setRejectReason(rs.getString("reject_reason"));
                Timestamp ts = rs.getTimestamp("uploaded_at");
                if (ts != null) p.setUploadedAt(ts.toLocalDateTime());
                return p;
            }
        }
    }

    public List<Map<String, Object>> findAllWithDetails(String status) throws SQLException {
        StringBuilder sql = new StringBuilder("""
                SELECT p.*, l.lesson_date, s.full_name AS student_name,
                       u.full_name AS tutor_name, u.specialization AS tutor_spec
                FROM payments p
                JOIN lessons l ON p.lesson_id = l.id
                JOIN students s ON l.student_id = s.id
                JOIN users u ON l.tutor_id = u.id
                """);
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            sql.append(" WHERE p.status = ?");
        }
        sql.append(" ORDER BY p.uploaded_at DESC");

        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
                ps.setString(1, status.toUpperCase());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("lessonId", rs.getLong("lesson_id"));
                    row.put("lessonDate", rs.getDate("lesson_date").toLocalDate());
                    row.put("tutorName", rs.getString("tutor_name"));
                    row.put("tutorSpec", rs.getString("tutor_spec"));
                    row.put("studentName", rs.getString("student_name"));
                    row.put("amount", rs.getBigDecimal("amount"));
                    row.put("receiptPath", rs.getString("receipt_path"));
                    row.put("status", rs.getString("status"));
                    row.put("rejectReason", rs.getString("reject_reason"));
                    Timestamp ts = rs.getTimestamp("uploaded_at");
                    row.put("uploadedAt", ts != null ? ts.toLocalDateTime() : null);
                    list.add(row);
                }
            }
        }
        return list;
    }

    public Map<String, Object> getDirectorStats(LocalDate from, LocalDate to) throws SQLException {
        Map<String, Object> stats = new LinkedHashMap<>();
        try (Connection conn = DbConfig.getConnection()) {
            // Сумма и количество платежей на проверке и подтверждённых
            String sqlPay = """
                    SELECT
                      COALESCE(SUM(CASE WHEN status = 'PENDING' THEN amount ELSE 0 END), 0) AS pending_total,
                      SUM(CASE WHEN status = 'PENDING' THEN 1 ELSE 0 END) AS pending_count,
                      SUM(CASE WHEN status = 'CONFIRMED' THEN 1 ELSE 0 END) AS confirmed_count
                    FROM payments
                    """;
            try (PreparedStatement ps = conn.prepareStatement(sqlPay);
                 ResultSet rs = ps.executeQuery()) {
                rs.next();
                stats.put("pendingTotal", rs.getBigDecimal("pending_total"));
                stats.put("pendingCount", rs.getInt("pending_count"));
                stats.put("confirmedCount", rs.getInt("confirmed_count"));
            }

            // Подтверждённая выручка и чистая прибыль за выбранную неделю
            String sqlWeek = """
                    SELECT
                      COALESCE(SUM(price_total), 0) AS confirmed_week,
                      COALESCE(SUM(price_total - tutor_share), 0) AS net_profit
                    FROM lessons
                    WHERE status = 'PAID' AND lesson_date BETWEEN ? AND ?
                    """;
            try (PreparedStatement ps = conn.prepareStatement(sqlWeek)) {
                ps.setDate(1, java.sql.Date.valueOf(from));
                ps.setDate(2, java.sql.Date.valueOf(to));
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    stats.put("confirmedWeekTotal", rs.getBigDecimal("confirmed_week"));
                    stats.put("netProfit", rs.getBigDecimal("net_profit"));
                }
            }
        }
        return stats;
    }

    public boolean hasActivePayment(Long lessonId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM payments WHERE lesson_id = ? AND status IN ('PENDING', 'CONFIRMED')";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, lessonId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    public List<Map<String, Object>> findActiveRejectedByTutor(Long tutorId) throws SQLException {
        String sql = """
                SELECT p.id, p.lesson_id, p.amount, p.reject_reason, p.uploaded_at,
                       l.lesson_date, l.start_time, l.end_time,
                       s.full_name AS student_name, s.grade AS student_grade
                FROM payments p
                JOIN lessons l ON p.lesson_id = l.id
                JOIN students s ON l.student_id = s.id
                WHERE l.tutor_id = ?
                  AND l.status = 'COMPLETED'
                  AND p.status = 'REJECTED'
                  AND p.id = (SELECT MAX(p2.id) FROM payments p2 WHERE p2.lesson_id = l.id)
                ORDER BY l.lesson_date DESC, p.id DESC
                """;
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, tutorId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("lessonId", rs.getLong("lesson_id"));
                    row.put("lessonDate", rs.getDate("lesson_date").toLocalDate());
                    row.put("startTime", rs.getTime("start_time").toLocalTime());
                    row.put("endTime", rs.getTime("end_time").toLocalTime());
                    row.put("studentName", rs.getString("student_name"));
                    row.put("studentGrade", rs.getString("student_grade"));
                    row.put("amount", rs.getBigDecimal("amount"));
                    row.put("rejectReason", rs.getString("reject_reason"));
                    Timestamp ts = rs.getTimestamp("uploaded_at");
                    row.put("uploadedAt", ts != null ? ts.toLocalDateTime() : null);
                    list.add(row);
                }
            }
        }
        return list;
    }

    public void updateStatus(Connection conn, Long paymentId, String status) throws SQLException {
        updateStatus(conn, paymentId, status, null);
    }

    public void updateStatus(Connection conn, Long paymentId, String status, String rejectReason) throws SQLException {
        String sql = "UPDATE payments SET status = ?, reject_reason = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            if (rejectReason == null || rejectReason.isBlank()) {
                ps.setNull(2, Types.VARCHAR);
            } else {
                ps.setString(2, rejectReason.trim());
            }
            ps.setLong(3, paymentId);
            ps.executeUpdate();
        }
    }
}