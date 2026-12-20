package edtech.dao;

import edtech.config.DbConfig;
import edtech.model.Payout;

import java.math.BigDecimal;
import java.sql.*;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;
import java.util.*;

public class PayoutDao {

    // Список всех репетиторов с суммой к выплате и числом невыплаченных занятий с прошлых недель
    public List<Map<String, Object>> getPendingSalaries() throws SQLException {
        LocalDate currentWeekMonday = LocalDate.now().with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        String sql = """
                SELECT u.id AS tutor_id, u.full_name, u.specialization,
                       COUNT(l.id) AS lessons_count,
                       COALESCE(SUM(l.tutor_share), 0) AS unpaid_amount,
                       COALESCE(SUM(CASE WHEN l.id IS NOT NULL AND l.lesson_date < ? THEN 1 ELSE 0 END), 0) AS prev_week_lessons_count,
                       COALESCE(SUM(CASE WHEN l.id IS NOT NULL AND l.lesson_date < ? THEN l.tutor_share ELSE 0 END), 0) AS prev_week_amount,
                       MIN(l.lesson_date) AS oldest_lesson_date
                FROM users u
                LEFT JOIN lessons l
                  ON l.tutor_id = u.id AND l.status = 'PAID' AND l.payout_id IS NULL
                WHERE u.role = 'TUTOR'
                GROUP BY u.id, u.full_name, u.specialization
                ORDER BY u.full_name
                """;
        List<Map<String, Object>> list = new ArrayList<>();
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            java.sql.Date weekStartDate = java.sql.Date.valueOf(currentWeekMonday);
            ps.setDate(1, weekStartDate);
            ps.setDate(2, weekStartDate);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Map<String, Object> row = new LinkedHashMap<>();
                    row.put("tutorId", rs.getLong("tutor_id"));
                    row.put("tutorName", rs.getString("full_name"));
                    row.put("specialization", rs.getString("specialization"));
                    row.put("lessonsCount", rs.getInt("lessons_count"));
                    row.put("unpaidAmount", rs.getBigDecimal("unpaid_amount"));
                    row.put("prevWeekLessonsCount", rs.getInt("prev_week_lessons_count"));
                    row.put("prevWeekAmount", rs.getBigDecimal("prev_week_amount"));
                    java.sql.Date oldest = rs.getDate("oldest_lesson_date");
                    row.put("oldestLessonDate", oldest != null ? oldest.toLocalDate() : null);
                    list.add(row);
                }
            }
        }
        return list;
    }

    // Уведомление директору о необходимости отметить выплату зарплаты
    // Срабатывает в воскресенье либо если есть невыплаченные занятия с предыдущей недели (или раньше)
    public Map<String, Object> getSalaryReminder() throws SQLException {
        LocalDate today = LocalDate.now();
        boolean isSunday = today.getDayOfWeek() == DayOfWeek.SUNDAY;
        LocalDate currentWeekMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));

        String sql = """
                SELECT
                  COUNT(*) AS unpaid_lessons_count,
                  COUNT(DISTINCT tutor_id) AS tutors_to_pay_count,
                  COALESCE(SUM(tutor_share), 0) AS total_unpaid_amount,
                  COALESCE(SUM(CASE WHEN lesson_date < ? THEN 1 ELSE 0 END), 0) AS prev_week_lessons_count,
                  COUNT(DISTINCT CASE WHEN lesson_date < ? THEN tutor_id ELSE NULL END) AS tutors_prev_week_count,
                  COALESCE(SUM(CASE WHEN lesson_date < ? THEN tutor_share ELSE 0 END), 0) AS prev_week_amount,
                  MIN(lesson_date) AS oldest_lesson_date
                FROM lessons
                WHERE status = 'PAID' AND payout_id IS NULL
                """;

        Map<String, Object> res = new LinkedHashMap<>();
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            java.sql.Date weekStartDate = java.sql.Date.valueOf(currentWeekMonday);
            ps.setDate(1, weekStartDate);
            ps.setDate(2, weekStartDate);
            ps.setDate(3, weekStartDate);
            try (ResultSet rs = ps.executeQuery()) {
                rs.next();
                int unpaidLessons = rs.getInt("unpaid_lessons_count");
                int tutorsToPay = rs.getInt("tutors_to_pay_count");
                BigDecimal totalUnpaid = rs.getBigDecimal("total_unpaid_amount");
                int prevWeekLessons = rs.getInt("prev_week_lessons_count");
                int tutorsPrevWeek = rs.getInt("tutors_prev_week_count");
                BigDecimal prevWeekAmount = rs.getBigDecimal("prev_week_amount");
                java.sql.Date oldest = rs.getDate("oldest_lesson_date");

                boolean hasPrevWeekUnpaid = prevWeekLessons > 0;
                boolean shouldNotify = unpaidLessons > 0 && (isSunday || hasPrevWeekUnpaid);

                String reason = null;
                if (shouldNotify) {
                    if (isSunday && hasPrevWeekUnpaid) {
                        reason = "Сегодня воскресенье, а также ожидают выплаты занятия с предыдущей недели";
                    } else if (hasPrevWeekUnpaid) {
                        reason = "Ожидают выплаты подтверждённые занятия с предыдущей недели";
                    } else {
                        reason = "Сегодня воскресенье — не забудьте отметить выплату зарплаты преподавателям";
                    }
                }

                res.put("shouldNotify", shouldNotify);
                res.put("isSunday", isSunday);
                res.put("hasPrevWeekUnpaid", hasPrevWeekUnpaid);
                res.put("tutorsToPayCount", tutorsToPay);
                res.put("tutorsPrevWeekCount", tutorsPrevWeek);
                res.put("unpaidLessonsCount", unpaidLessons);
                res.put("prevWeekLessonsCount", prevWeekLessons);
                res.put("totalUnpaidAmount", totalUnpaid);
                res.put("prevWeekAmount", prevWeekAmount);
                res.put("oldestLessonDate", oldest != null ? oldest.toLocalDate() : null);
                res.put("reason", reason);
            }
        }
        return res;
    }

    // История выплат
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