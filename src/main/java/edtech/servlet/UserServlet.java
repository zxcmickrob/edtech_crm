package edtech.servlet;

import edtech.dao.UserDao;
import edtech.model.Role;
import edtech.model.User;
import edtech.util.JsonUtil;
import edtech.util.PasswordUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.sql.SQLIntegrityConstraintViolationException;
import java.util.List;
import java.util.Map;

@WebServlet("/api/users/*")
public class UserServlet extends HttpServlet {
    private final UserDao userDao = new UserDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() == Role.TUTOR) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Доступ запрещён");
            return;
        }
        try {
            if (current.getRole() == Role.MANAGER) {
                JsonUtil.write(resp, HttpServletResponse.SC_OK, userDao.findByRole(Role.TUTOR));
                return;
            }
            String roleParam = req.getParameter("role");
            List<User> users = (roleParam != null && !roleParam.isBlank())
                    ? userDao.findByRole(Role.valueOf(roleParam.toUpperCase()))
                    : userDao.findAll();
            JsonUtil.write(resp, HttpServletResponse.SC_OK, users);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Ошибка запроса: " + e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() != Role.DIRECTOR) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Только директор может создавать сотрудников");
            return;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, String> body = JsonUtil.read(req, Map.class);
            String login = body.get("login");
            String password = body.get("password");
            String fullName = body.get("fullName");
            if (login == null || login.isBlank() || password == null || password.isBlank()
                    || fullName == null || fullName.isBlank()) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Заполните логин, пароль и ФИО");
                return;
            }
            User u = new User();
            u.setLogin(login.trim());
            u.setPasswordHash(PasswordUtil.hash(password));
            u.setFullName(fullName.trim());
            u.setRole(Role.valueOf(body.getOrDefault("role", "TUTOR").toUpperCase()));
            u.setSpecialization(body.get("specialization"));

            userDao.create(u);
            JsonUtil.write(resp, HttpServletResponse.SC_CREATED, u);
        } catch (SQLIntegrityConstraintViolationException e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Пользователь с таким логином уже существует");
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Ошибка создания: " + e.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() != Role.DIRECTOR) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Только директор может редактировать сотрудников");
            return;
        }
        Long id = parseId(req.getPathInfo());
        if (id == null) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректный ID");
            return;
        }
        try {
            User existing = userDao.findById(id);
            if (existing == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Пользователь не найден");
                return;
            }
            @SuppressWarnings("unchecked")
            Map<String, String> body = JsonUtil.read(req, Map.class);
            if (body.get("fullName") != null) existing.setFullName(body.get("fullName"));
            if (body.containsKey("specialization")) existing.setSpecialization(body.get("specialization"));
            String newPass = body.get("password");
            existing.setPasswordHash((newPass != null && !newPass.isBlank()) ? PasswordUtil.hash(newPass) : null);

            userDao.update(existing);
            JsonUtil.write(resp, HttpServletResponse.SC_OK, userDao.findById(id));
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Ошибка обновления: " + e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() != Role.DIRECTOR) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Только директор может удалять сотрудников");
            return;
        }
        Long id = parseId(req.getPathInfo());
        if (id == null || id.equals(current.getId())) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректный ID");
            return;
        }
        try {
            boolean deleted = userDao.delete(id);
            if (!deleted) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Пользователь не найден");
                return;
            }
            JsonUtil.write(resp, HttpServletResponse.SC_OK, Map.of("status", "deleted"));
        } catch (SQLIntegrityConstraintViolationException e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, "Нельзя удалить преподавателя, у которого есть ученики или занятия");
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Ошибка удаления: " + e.getMessage());
        }
    }

    private Long parseId(String pathInfo) {
        if (pathInfo == null || pathInfo.length() <= 1) return null;
        try {
            return Long.parseLong(pathInfo.substring(1));
        } catch (NumberFormatException e) {
            return null;
        }
    }
}