package edtech.config;

import edtech.dao.UserDao;
import edtech.model.Role;
import edtech.model.User;
import edtech.util.PasswordUtil;
import jakarta.servlet.ServletContextEvent;
import jakarta.servlet.ServletContextListener;
import jakarta.servlet.annotation.WebListener;

@WebListener
public class AppLife implements ServletContextListener {

    @Override
    public void contextInitialized(ServletContextEvent sce) {
        try {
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