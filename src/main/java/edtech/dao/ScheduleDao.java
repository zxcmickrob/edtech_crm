package edtech.dao;

import edtech.config.DbConfig;
import edtech.model.Schedule;

import java.sql.*;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class ScheduleDao {

    public boolean hasOverlap(Long tutorId, int dayOfWeek, LocalTime start, LocalTime end) throws SQLException {
        String sql = """
                SELECT COUNT(*) FROM schedules
                WHERE tutor_id = ? AND day_of_week = ? AND is_active = TRUE
                  AND start_time < ? AND end_time > ?
                """;
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, tutorId);
            ps.setInt(2, dayOfWeek);
            ps.setTime(3, Time.valueOf(end));
            ps.setTime(4, Time.valueOf(start));
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() && rs.getInt(1) > 0;
            }
        }
    }

    public List<Schedule> findAll(Long studentId, Long tutorId) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT * FROM schedules WHERE is_active = TRUE");
        List<Object> params = new ArrayList<>();
        if (studentId != null) {
            sql.append(" AND student_id = ?");
            params.add(studentId);
        }
        if (tutorId != null) {
            sql.append(" AND tutor_id = ?");
            params.add(tutorId);
        }
        sql.append(" ORDER BY day_of_week, start_time");

        List<Schedule> list = new ArrayList<>();
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    public Schedule findById(Long id) throws SQLException {
        String sql = "SELECT * FROM schedules WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public Schedule create(Connection conn, Schedule s) throws SQLException {
        String sql = "INSERT INTO schedules (student_id, tutor_id, day_of_week, start_time, end_time, is_active) VALUES (?, ?, ?, ?, ?, TRUE)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, s.getStudentId());
            ps.setLong(2, s.getTutorId());
            ps.setInt(3, s.getDayOfWeek());
            ps.setTime(4, Time.valueOf(s.getStartTime()));
            ps.setTime(5, Time.valueOf(s.getEndTime()));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    s.setId(keys.getLong(1));
                }
            }
        }
        s.setActive(true);
        return s;
    }

    public Schedule create(Schedule s) throws SQLException {
        try (Connection conn = DbConfig.getConnection()) {
            return create(conn, s);
        }
    }

    public boolean delete(Long id) throws SQLException {
        String sql = "DELETE FROM schedules WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private Schedule mapRow(ResultSet rs) throws SQLException {
        Schedule s = new Schedule();
        s.setId(rs.getLong("id"));
        s.setStudentId(rs.getLong("student_id"));
        s.setTutorId(rs.getLong("tutor_id"));
        s.setDayOfWeek(rs.getInt("day_of_week"));
        s.setStartTime(rs.getTime("start_time").toLocalTime());
        s.setEndTime(rs.getTime("end_time").toLocalTime());
        s.setActive(rs.getBoolean("is_active"));
        return s;
    }
}