package edtech.dao;

import edtech.config.DbConfig;
import edtech.model.Lesson;

import java.math.BigDecimal;
import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class LessonDao {

    private static final String BASE_SELECT = """
            SELECT l.*, s.full_name AS student_name, s.grade AS student_grade,
                   s.student_rate AS student_rate, u.full_name AS tutor_name,
                   (SELECT p.status FROM payments p WHERE p.lesson_id = l.id ORDER BY p.id DESC LIMIT 1) AS payment_status,
                   (SELECT p.reject_reason FROM payments p WHERE p.lesson_id = l.id ORDER BY p.id DESC LIMIT 1) AS payment_reject_reason
            FROM lessons l
            JOIN students s ON l.student_id = s.id
            JOIN users u ON l.tutor_id = u.id
            """;

    public List<Lesson> findRange(LocalDate from, LocalDate to, Long tutorId) throws SQLException {
        StringBuilder sql = new StringBuilder(BASE_SELECT)
                .append(" WHERE l.lesson_date BETWEEN ? AND ?");
        if (tutorId != null) {
            sql.append(" AND l.tutor_id = ?");
        }
        sql.append(" ORDER BY l.lesson_date, l.start_time");

        List<Lesson> list = new ArrayList<>();
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            ps.setDate(1, Date.valueOf(from));
            ps.setDate(2, Date.valueOf(to));
            if (tutorId != null) {
                ps.setLong(3, tutorId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public Lesson findById(Long id) throws SQLException {
        String sql = BASE_SELECT + " WHERE l.id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public boolean hasOverlap(Connection conn, Long tutorId, LocalDate date, LocalTime start, LocalTime end, Long excludeId)
            throws SQLException {
        StringBuilder sql = new StringBuilder("""
                SELECT COUNT(*) FROM lessons
                WHERE tutor_id = ? AND lesson_date = ? AND status != 'CANCELLED'
                  AND start_time < ? AND end_time > ?
                """);
        if (excludeId != null) {
            sql.append(" AND id != ?");
        }
        try (PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            ps.setLong(1, tutorId);
            ps.setDate(2, Date.valueOf(date));
            ps.setTime(3, Time.valueOf(end));
            ps.setTime(4, Time.valueOf(start));
            if (excludeId != null) {
                ps.setLong(5, excludeId);
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    public boolean hasOverlap(Long tutorId, LocalDate date, LocalTime start, LocalTime end, Long excludeId)
            throws SQLException {
        try (Connection conn = DbConfig.getConnection()) {
            return hasOverlap(conn, tutorId, date, start, end, excludeId);
        }
    }

    public boolean hasPlannedTrial(Long studentId) throws SQLException {
        String sql = "SELECT COUNT(*) FROM lessons WHERE student_id = ? AND lesson_type = 'TRIAL' AND status = 'PLANNED'";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, studentId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    public Lesson create(Connection conn, Lesson l) throws SQLException {
        String sql = """
                INSERT INTO lessons
                (student_id, tutor_id, schedule_id, lesson_date, start_time, end_time,
                 lesson_type, status, price_total, tutor_share)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, l.getStudentId());
            ps.setLong(2, l.getTutorId());
            ps.setObject(3, l.getScheduleId(), Types.BIGINT);
            ps.setDate(4, Date.valueOf(l.getLessonDate()));
            ps.setTime(5, Time.valueOf(l.getStartTime()));
            ps.setTime(6, Time.valueOf(l.getEndTime()));
            ps.setString(7, l.getLessonType());
            ps.setString(8, l.getStatus());
            ps.setBigDecimal(9, l.getPriceTotal());
            ps.setBigDecimal(10, l.getTutorShare());
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    l.setId(keys.getLong(1));
                }
            }
        }
        return l;
    }

    public Lesson create(Lesson l) throws SQLException {
        try (Connection conn = DbConfig.getConnection()) {
            return create(conn, l);
        }
    }

    public void reschedule(Long id, LocalDate date, LocalTime start, LocalTime end,
                           BigDecimal priceTotal, BigDecimal tutorShare) throws SQLException {
        String sql = """
                UPDATE lessons
                SET lesson_date = ?, start_time = ?, end_time = ?, price_total = ?, tutor_share = ?
                WHERE id = ?
                """;
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(date));
            ps.setTime(2, Time.valueOf(start));
            ps.setTime(3, Time.valueOf(end));
            ps.setBigDecimal(4, priceTotal);
            ps.setBigDecimal(5, tutorShare);
            ps.setLong(6, id);
            ps.executeUpdate();
        }
    }

    public void updateStatus(Long id, String status) throws SQLException {
        String sql = "UPDATE lessons SET status = ? WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    public void deleteFuturePlannedBySchedule(Long scheduleId) throws SQLException {
        String sql = "DELETE FROM lessons WHERE schedule_id = ? AND status = 'PLANNED' AND lesson_date >= CURDATE()";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, scheduleId);
            ps.executeUpdate();
        }
    }

    private Lesson mapRow(ResultSet rs) throws SQLException {
        Lesson l = new Lesson();
        l.setId(rs.getLong("id"));
        l.setStudentId(rs.getLong("student_id"));
        l.setTutorId(rs.getLong("tutor_id"));
        long schId = rs.getLong("schedule_id");
        l.setScheduleId(rs.wasNull() ? null : schId);
        l.setLessonDate(rs.getDate("lesson_date").toLocalDate());
        l.setStartTime(rs.getTime("start_time").toLocalTime());
        l.setEndTime(rs.getTime("end_time").toLocalTime());
        l.setLessonType(rs.getString("lesson_type"));
        l.setStatus(rs.getString("status"));
        l.setPriceTotal(rs.getBigDecimal("price_total"));
        l.setTutorShare(rs.getBigDecimal("tutor_share"));
        long payId = rs.getLong("payout_id");
        l.setPayoutId(rs.wasNull() ? null : payId);

        l.setStudentName(rs.getString("student_name"));
        l.setStudentGrade(rs.getString("student_grade"));
        l.setStudentRate(rs.getBigDecimal("student_rate"));
        l.setTutorName(rs.getString("tutor_name"));
        l.setPaymentStatus(rs.getString("payment_status"));
        l.setPaymentRejectReason(rs.getString("payment_reject_reason"));
        return l;
    }
}