package edtech.dao;

import edtech.config.DbConfig;
import edtech.model.Student;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;

public class StudentDao {

    public List<Student> findAll(Long tutorId, Long managerId) throws SQLException {
        StringBuilder sql = new StringBuilder("SELECT * FROM students WHERE 1=1");
        List<Object> params = new ArrayList<>();

        if (tutorId != null) {
            sql.append(" AND tutor_id = ?");
            params.add(tutorId);
        }
        if (managerId != null) {
            sql.append(" AND manager_id = ?");
            params.add(managerId);
        }
        sql.append(" ORDER BY full_name");

        List<Student> list = new ArrayList<>();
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

    public Student findById(Long id) throws SQLException {
        String sql = "SELECT * FROM students WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? mapRow(rs) : null;
            }
        }
    }

    public Student create(Student s) throws SQLException {
        String sql = """
                INSERT INTO students
                (full_name, grade, contact_person, phone, telegram,
                 student_rate, tutor_rate, tutor_id, manager_id, comment, status)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, s.getFullName());
            ps.setString(2, s.getGrade());
            ps.setString(3, s.getContactPerson());
            ps.setString(4, s.getPhone());
            ps.setString(5, s.getTelegram());
            ps.setBigDecimal(6, s.getStudentRate());
            ps.setBigDecimal(7, s.getTutorRate());
            ps.setLong(8, s.getTutorId());
            ps.setObject(9, s.getManagerId(), Types.BIGINT);
            ps.setString(10, s.getComment());
            ps.setString(11, s.getStatus() != null ? s.getStatus() : "ACTIVE");
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) {
                    s.setId(keys.getLong(1));
                }
            }
        }
        return s;
    }

    public void update(Student s) throws SQLException {
        String sql = """
                UPDATE students
                SET full_name = ?, grade = ?, contact_person = ?, phone = ?, telegram = ?,
                    student_rate = ?, tutor_rate = ?, tutor_id = ?, comment = ?, status = ?
                WHERE id = ?
                """;
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, s.getFullName());
            ps.setString(2, s.getGrade());
            ps.setString(3, s.getContactPerson());
            ps.setString(4, s.getPhone());
            ps.setString(5, s.getTelegram());
            ps.setBigDecimal(6, s.getStudentRate());
            ps.setBigDecimal(7, s.getTutorRate());
            ps.setLong(8, s.getTutorId());
            ps.setString(9, s.getComment());
            ps.setString(10, s.getStatus());
            ps.setLong(11, s.getId());
            ps.executeUpdate();
        }
    }

    public void updateComment(Long id, String comment) throws SQLException {
        String sql = "UPDATE students SET comment = ? WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, comment);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    public void updateStatus(Long id, String status) throws SQLException {
        String sql = "UPDATE students SET status = ? WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setLong(2, id);
            ps.executeUpdate();
        }
    }

    public boolean delete(Long id) throws SQLException {
        String sql = "DELETE FROM students WHERE id = ?";
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    private Student mapRow(ResultSet rs) throws SQLException {
        Student s = new Student();
        s.setId(rs.getLong("id"));
        s.setFullName(rs.getString("full_name"));
        s.setGrade(rs.getString("grade"));
        s.setContactPerson(rs.getString("contact_person"));
        s.setPhone(rs.getString("phone"));
        s.setTelegram(rs.getString("telegram"));
        s.setStudentRate(rs.getBigDecimal("student_rate"));
        s.setTutorRate(rs.getBigDecimal("tutor_rate"));
        s.setTutorId(rs.getLong("tutor_id"));
        long mId = rs.getLong("manager_id");
        s.setManagerId(rs.wasNull() ? null : mId);
        s.setComment(rs.getString("comment"));
        s.setStatus(rs.getString("status"));
        return s;
    }
}