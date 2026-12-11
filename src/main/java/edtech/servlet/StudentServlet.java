package edtech.servlet;

import edtech.dao.StudentDao;
import edtech.model.Role;
import edtech.model.Student;
import edtech.model.User;
import edtech.util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@WebServlet("/api/students/*")
public class StudentServlet extends HttpServlet {
    private final StudentDao studentDao = new StudentDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        try {
            Long tutorFilter = parseLongParam(req.getParameter("tutorId"));
            Long managerFilter = null;

            if (current.getRole() == Role.TUTOR) {
                tutorFilter = current.getId(); // репетитор видит только своих
            } else if (current.getRole() == Role.MANAGER) {
                managerFilter = current.getId(); // менеджер видит только кого привёл сам
            }

            List<Student> students = studentDao.findAll(tutorFilter, managerFilter);
            JsonUtil.write(resp, HttpServletResponse.SC_OK, students);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, "Ошибка загрузки учеников: " + e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        try {
            Student s = JsonUtil.read(req, Student.class);
            if (s.getFullName() == null || s.getFullName().isBlank()) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Укажите имя ученика");
                return;
            }
            if (s.getStudentRate() == null || s.getStudentRate().compareTo(BigDecimal.ZERO) <= 0
                    || s.getTutorRate() == null || s.getTutorRate().compareTo(BigDecimal.ZERO) < 0
                    || s.getTutorRate().compareTo(s.getStudentRate()) > 0) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректные ставки: ставка репетитора не может превышать цену для ученика");
                return;
            }
            if (current.getRole() == Role.MANAGER) {
                s.setManagerId(current.getId());
                s.setStatus("TRIAL");
            } else if (current.getRole() == Role.TUTOR) {
                s.setTutorId(current.getId());
            }
            if (s.getTutorId() == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Выберите преподавателя");
                return;
            }
            if (s.getStatus() == null || s.getStatus().isBlank()) {
                s.setStatus("ACTIVE");
            }
            studentDao.create(s);
            JsonUtil.write(resp, HttpServletResponse.SC_CREATED, s);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Ошибка создания ученика: " + e.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        Long id = parseId(req.getPathInfo());
        if (id == null) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректный ID");
            return;
        }
        try {
            Student existing = studentDao.findById(id);
            if (existing == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Ученик не найден");
                return;
            }
            Student incoming = JsonUtil.read(req, Student.class);

            // Репетитор может редактировать только комментарий своего ученика
            if (current.getRole() == Role.TUTOR) {
                if (!current.getId().equals(existing.getTutorId())) {
                    JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Чужой ученик");
                    return;
                }
                studentDao.updateComment(id, incoming.getComment());
                JsonUtil.write(resp, HttpServletResponse.SC_OK, studentDao.findById(id));
                return;
            }

            // Менеджер может редактировать только своих учеников
            if (current.getRole() == Role.MANAGER && !current.getId().equals(existing.getManagerId())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Чужой ученик");
                return;
            }

            incoming.setId(id);
            if (incoming.getStudentRate() == null || incoming.getStudentRate().compareTo(BigDecimal.ZERO) <= 0
                    || incoming.getTutorRate() == null || incoming.getTutorRate().compareTo(BigDecimal.ZERO) < 0
                    || incoming.getTutorRate().compareTo(incoming.getStudentRate()) > 0) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректные ставки: ставка репетитора не может превышать цену для ученика");
                return;
            }
            if (current.getRole() == Role.MANAGER || incoming.getStatus() == null) {
                incoming.setStatus(existing.getStatus());
            }
            if (incoming.getTutorId() == null) incoming.setTutorId(existing.getTutorId());
            studentDao.update(incoming);
            JsonUtil.write(resp, HttpServletResponse.SC_OK, studentDao.findById(id));
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Ошибка обновления ученика: " + e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        Long id = parseId(req.getPathInfo());
        if (id == null) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректный ID");
            return;
        }
        try {
            Student existing = studentDao.findById(id);
            if (existing == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Ученик не найден");
                return;
            }
            if (current.getRole() == Role.TUTOR && !current.getId().equals(existing.getTutorId())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Чужой ученик");
                return;
            }
            if (current.getRole() == Role.MANAGER && !current.getId().equals(existing.getManagerId())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Чужой ученик");
                return;
            }
            if (current.getRole() == Role.MANAGER && !"TRIAL".equals(existing.getStatus())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Менеджер может удалять только пробных учеников");
                return;
            }
            studentDao.delete(id);
            JsonUtil.write(resp, HttpServletResponse.SC_OK, Map.of("status", "deleted"));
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

    private Long parseLongParam(String value) {
        if (value == null || value.isBlank()) return null;
        return Long.parseLong(value);
    }
}