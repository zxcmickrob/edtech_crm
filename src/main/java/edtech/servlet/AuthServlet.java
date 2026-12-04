package edtech.servlet;

import edtech.dao.UserDao;
import edtech.model.User;
import edtech.util.JsonUtil;
import edtech.util.PasswordUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.util.Map;

@WebServlet("/api/auth/*")
public class AuthServlet extends HttpServlet {
    private final UserDao userDao = new UserDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        if ("/me".equals(req.getPathInfo())) {
            User user = (User) req.getSession(false).getAttribute("user");
            JsonUtil.write(resp, HttpServletResponse.SC_OK, user);
        } else {
            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Не найден");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();

        if ("/login".equals(path)) {
            handleLogin(req, resp);
        } else if ("/logout".equals(path)) {
            HttpSession session = req.getSession(false);
            if (session != null) {
                session.invalidate();
            }
            JsonUtil.write(resp, HttpServletResponse.SC_OK, Map.of("status", "ok"));
        } else {
            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Не найден");
        }
    }

    private void handleLogin(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        try {
            @SuppressWarnings("unchecked")
            Map<String, String> body = JsonUtil.read(req, Map.class);
            String login = body.get("login");
            String password = body.get("password");

            User user = userDao.findByLogin(login);
            if (user == null || !PasswordUtil.check(password, user.getPasswordHash())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_UNAUTHORIZED, "Неверный логин или пароль");
                return;
            }

            HttpSession session = req.getSession(true);
            session.setAttribute("user", user);
            JsonUtil.write(resp, HttpServletResponse.SC_OK, user);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Ошибка входа: " + e.getMessage());
        }
    }
}