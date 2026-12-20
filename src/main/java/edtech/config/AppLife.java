package edtech.config;

import edtech.dao.UserDao;
import edtech.model.Role;
import edtech.model.User;
import edtech.util.PasswordUtil;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;

@WebListener
public class AppLife implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        try {
            ensurePaymentsRejectReasonColumn();

            UserDao userDao = new UserDao();
            if (userDao.countAll() == 0) {
                createUser(userDao, "director", "director123", "Директор", Role.DIRECTOR, null);
                createUser(userDao, "tutor", "tutor123", "Преподаватель", Role.TUTOR, "Математика");
                createUser(userDao, "manager", "manager123", "Менеджер", Role.MANAGER, null);
            }
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void ensurePaymentsRejectReasonColumn() throws Exception {
        String checkSql = """
                SELECT COUNT(*)
                FROM INFORMATION_SCHEMA.COLUMNS
                WHERE TABLE_SCHEMA = DATABASE()
                  AND TABLE_NAME = 'payments'
                  AND COLUMN_NAME = 'reject_reason'
                """;
        try (Connection conn = DbConfig.getConnection();
             PreparedStatement ps = conn.prepareStatement(checkSql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next() && rs.getInt(1) == 0) {
                try (Statement st = conn.createStatement()) {
                    st.executeUpdate("ALTER TABLE payments ADD COLUMN reject_reason TEXT NULL AFTER status");
                }
            }
        }
    }

    private void createUser(UserDao dao, String login, String pass, String name, Role role, String spec) throws Exception {
        User u = new User();
        u.setLogin(login);
        u.setPasswordHash(PasswordUtil.hash(pass));
        u.setFullName(name);
        u.setRole(role);
        u.setSpecialization(spec);
        dao.create(u);
    }

    @Override
    public void contextDestroyed(ServletContextEvent sce) {
        DbConfig.close();
    }
}