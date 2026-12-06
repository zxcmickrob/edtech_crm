package edtech.dao;

import edtech.config.DbConfig;
import edtech.model.Availability;

import java.sql.*;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

public class AvailabilityDao {

    public boolean hasOverlap(Long tutorId, LocalDate date, LocalTime start, LocalTime end) throws SQLException {
        return hasOverlap(tutorId, date, start, end, null);
    }

    public boolean hasOverlap(Long tutorId, LocalDate date, LocalTime start, LocalTime end, Long excludeId)
            throws SQLException {
        StringBuilder sql = new StringBuilder("""
                SELECT COUNT(*) FROM availability
                WHERE tutor_id = ? AND slot_date = ? AND is_booked = FALSE
                  AND start_time < ? AND end_time > ?
                """);
        if (excludeId != null) {
            sql.append(" AND id != ?");
        }
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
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

    public List<Availability> findAvailable(LocalDate from, LocalDate to, Long tutorId) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT * FROM availability WHERE is_booked = FALSE AND slot_date BETWEEN ? AND ?");
        if (tutorId != null) {
            sql.append(" AND tutor_id = ?");
        }
        sql.append(" ORDER BY slot_date, start_time");

        List<Availability> list = new ArrayList<>();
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

    public Availability findById(Long id) throws SQLException {
        String sql = "SELECT * FROM availability WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public Availability create(Connection conn, Availability slot) throws SQLException {
        String sql = "INSERT INTO availability (tutor_id, slot_date, start_time, end_time, is_booked) VALUES (?, ?, ?, ?, FALSE)";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setLong(1, slot.getTutorId());
            ps.setDate(2, Date.valueOf(slot.getSlotDate()));
            ps.setTime(3, Time.valueOf(slot.getStartTime()));
            ps.setTime(4, Time.valueOf(slot.getEndTime()));
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    slot.setId(keys.getLong(1));
                }
            }
        }
        slot.setBooked(false);
        return slot;
    }

    public Availability create(Availability slot) throws SQLException {
        try (Connection conn = DbConfig.getConnection()) {
            return create(conn, slot);
        }
    }

    public void markBooked(Connection conn, Long id, boolean booked) throws SQLException {
        String sql = "UPDATE availability SET is_booked = ? WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setBoolean(1, booked);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    public void bookSlot(Connection conn, Long id, LocalTime start, LocalTime end) throws SQLException {
        String sql = "UPDATE availability SET start_time = ?, end_time = ?, is_booked = TRUE WHERE id = ?";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setTime(1, Time.valueOf(start));
            ps.setTime(2, Time.valueOf(end));
            ps.setLong(3, id);
            ps.executeUpdate();
        }
    }

    public void unbookMatchingSlot(Long tutorId, LocalDate date, LocalTime start, LocalTime end) throws SQLException {
        String sql = """
                UPDATE availability SET is_booked = FALSE
                WHERE tutor_id = ? AND slot_date = ? AND is_booked = TRUE
                  AND start_time = ? AND end_time = ?
                """;
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, tutorId);
            ps.setDate(2, Date.valueOf(date));
            ps.setTime(3, Time.valueOf(start));
            ps.setTime(4, Time.valueOf(end));
            ps.executeUpdate();
        }
    }

    public void update(Long id, LocalDate date, LocalTime start, LocalTime end) throws SQLException {
        String sql = "UPDATE availability SET slot_date = ?, start_time = ?, end_time = ? WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setDate(1, Date.valueOf(date));
            ps.setTime(2, Time.valueOf(start));
            ps.setTime(3, Time.valueOf(end));
            ps.setLong(4, id);
            ps.executeUpdate();
        }
    }

    public boolean delete(Long id) throws SQLException {
        String sql = "DELETE FROM availability WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private Availability mapRow(ResultSet rs) throws SQLException {
        Availability slot = new Availability();
        slot.setId(rs.getLong("id"));
        slot.setTutorId(rs.getLong("tutor_id"));
        slot.setSlotDate(rs.getDate("slot_date").toLocalDate());
        slot.setStartTime(rs.getTime("start_time").toLocalTime());
        slot.setEndTime(rs.getTime("end_time").toLocalTime());
        slot.setBooked(rs.getBoolean("is_booked"));
        return slot;
    }
}