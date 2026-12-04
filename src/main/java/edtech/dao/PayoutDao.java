package edtech.dao;

import edtech.config.DbConfig;
import edtech.model.Payout;

import java.sql.*;
import java.time.LocalDate;
import java.util.*;

public class PayoutDao {

    // Список всех репетиторов с суммой к выплате (вкладка "Зарплаты" директора)
    public List<Map<String, Object>> getPendingSalaries() throws SQLException {
        String sql = """
                SELECT u.id AS tutor_id, u.full_name, u.specialization,
                       COUNT(l.id) AS lessons_count,
                       COALESCE(SUM(l.tutor_share), 0) AS unpaid_amount
                FROM users u
                LEFT JOIN lessons l
                  ON l.tutor_id = u.id AND l.status = 'PAID' AND l.payout_id IS NULL
                WHERE u.role = 'TUTOR'
                GROUP BY u.id, u.full_name, u.specialization
                ORDER BY u.full_name
                """;
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("tutorId", rs.getLong("tutor_id"));
                row.put("tutorName", rs.getString("full_name"));
                row.put("specialization", rs.getString("specialization"));
                row.put("lessonsCount", rs.getInt("lessons_count"));
                row.put("unpaidAmount", rs.getBigDecimal("unpaid_amount"));
                list.add(row);
            }
        }
        return list;
    }

    // История выплат (для директора — все, для репетитора — только его)
    public List<Map<String, Object>> findHistory(Long tutorId) throws SQLException {
        StringBuilder sql = new StringBuilder("""
                SELECT p.*, u.full_name AS tutor_name, u.specialization
                FROM payouts p
                JOIN users u ON p.tutor_id = u.id
                """);
        if (tutorId != null) {
            sql.append(" WHERE p.tutor_id = ?");
        }
        sql.append(" ORDER BY p.paid_at DESC");

        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            if (tutorId != null) {
                ps.setLong(1, tutorId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("id", rs.getLong("id"));
                    row.put("tutorId", rs.getLong("tutor_id"));
                    row.put("tutorName", rs.getString("tutor_name"));
                    row.put("specialization", rs.getString("specialization"));
                    row.put("amount", rs.getBigDecimal("amount"));
                    row.put("lessonsCount", rs.getInt("lessons_count"));
                    Timestamp ts = rs.getTimestamp("paid_at");
                    row.put("paidAt", ts != null ? ts.toLocalDateTime() : null);
                    list.add(row);
                }
            }
        }
        return list;
    }

    // Статистика доходов для кабинета репетитора
    public Map<String, Object> getTutorIncomeStats(Long tutorId, LocalDate from, LocalDate to) throws SQLException {
        Map<String, Object> stats = new LinkedHashMap<>();
        try (Connection conn = DbConfig.getConnection()) {
            String sqlWeek = """
                    SELECT
                      SUM(CASE WHEN status IN ('COMPLETED', 'PAID') THEN 1 ELSE 0 END) AS completed_count,
                      SUM(CASE WHEN status = 'CANCELLED' THEN 1 ELSE 0 END) AS cancelled_count,
                      COALESCE(SUM(CASE WHEN status = 'PAID' THEN tutor_share ELSE 0 END), 0) AS confirmed_income,
                      COALESCE(SUM(CASE WHEN status = 'COMPLETED' THEN tutor_share ELSE 0 END), 0) AS pending_income
                    FROM lessons
                    WHERE tutor_id = ? AND lesson_date BETWEEN ? AND ?
                    """;
            try (PreparedStatement ps = conn.prepareStatement(sqlWeek)) {
                ps.setLong(1, tutorId);
                ps.setDate(2, java.sql.Date.valueOf(from));
                ps.setDate(3, java.sql.Date.valueOf(to));
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    stats.put("completedCount", rs.getInt("completed_count"));
                    stats.put("cancelledCount", rs.getInt("cancelled_count"));
                    stats.put("confirmedIncome", rs.getBigDecimal("confirmed_income"));
                    stats.put("pendingIncome", rs.getBigDecimal("pending_income"));
                }
            }

            String sqlBalance = """
                    SELECT COALESCE(SUM(tutor_share), 0) AS unpaid_balance
                    FROM lessons
                    WHERE tutor_id = ? AND status = 'PAID' AND payout_id IS NULL
                    """;
            try (PreparedStatement ps = conn.prepareStatement(sqlBalance)) {
                ps.setLong(1, tutorId);
                try (ResultSet rs = ps.executeQuery()) {
                    rs.next();
                    stats.put("unpaidBalance", rs.getBigDecimal("unpaid_balance"));
                }
            }
        }
        return stats;
    }

    public Payout create(Connection conn, Payout p) throws SQLException {
        String sql = "INSERT INTO payouts (tutor_id, director_id, amount, lessons_count) VALUES (?, ?, ?, ?)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, p.getTutorId());
            ps.setLong(2, p.getDirectorId());
            ps.setBigDecimal(3, p.getAmount());
            ps.setInt(4, p.getLessonsCount());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    p.setId(keys.getLong(1));
                }
            }
        }
        return p;
    }

    public void attachUnpaidLessons(Connection conn, Long tutorId, Long payoutId) throws SQLException {
        String sql = "UPDATE lessons SET payout_id = ? WHERE tutor_id = ? AND status = 'PAID' AND payout_id IS NULL";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, payoutId);
            ps.setLong(2, tutorId);
            ps.executeUpdate();
        }
    }
}