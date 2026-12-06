package edtech.servlet;

import edtech.dao.LessonDao;
import edtech.dao.StudentDao;
import edtech.model.Lesson;
import edtech.model.Role;
import edtech.model.Student;
import edtech.model.User;
import edtech.service.LessonService;
import edtech.util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

@WebServlet("/api/lessons/*")
public class LessonServlet extends HttpServlet {
    private final LessonDao lessonDao = new LessonDao();
    private final StudentDao studentDao = new StudentDao();
    private final LessonService lessonService = new LessonService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        try {
            LocalDate from = LocalDate.parse(req.getParameter("from"));
            LocalDate to = LocalDate.parse(req.getParameter("to"));
            Long tutorId = current.getRole() == Role.TUTOR
                    ? current.getId()
                    : parseLong(req.getParameter("tutorId"));
            List<Lesson> lessons = lessonDao.findRange(from, to, tutorId);
            JsonUtil.write(resp, HttpServletResponse.SC_OK, lessons);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Укажите from и to (YYYY-MM-DD)");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();
        User current = (User) req.getSession(false).getAttribute("user");
        try {
            // POST /api/lessons/{id}/trial-result
            if (path != null && path.endsWith("/trial-result")) {
                if (current.getRole() == Role.MANAGER) {
                    JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Итог пробного отмечает репетитор или директор");
                    return;
                }
                Long id = Long.parseLong(path.substring(1).split("/")[0]);
                Lesson existing = lessonDao.findById(id);
                if (existing == null) {
                    JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Занятие не найдено");
                    return;
                }
                if (current.getRole() == Role.TUTOR && !current.getId().equals(existing.getTutorId())) {
                    JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Чужое занятие");
                    return;
                }
                @SuppressWarnings("unchecked")
                Map<String, String> body = JsonUtil.read(req, Map.class);
                String res = lessonService.handleTrialResult(id, body.get("decision"));
                JsonUtil.write(resp, HttpServletResponse.SC_OK, Map.of("result", res));
                return;
            }

            // POST /api/lessons — создание разового или пробного занятия
            @SuppressWarnings("unchecked")
            Map<String, Object> body = JsonUtil.read(req, Map.class);
            Long studentId = ((Number) body.get("studentId")).longValue();
            Student student = studentDao.findById(studentId);
            if (student == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Ученик не найден");
                return;
            }
            if (current.getRole() == Role.TUTOR && !current.getId().equals(student.getTutorId())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Можно ставить занятия только своим ученикам");
                return;
            }
            if (current.getRole() == Role.MANAGER && !current.getId().equals(student.getManagerId())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Можно записывать на пробное только своих учеников");
                return;
            }
            LocalDate date = LocalDate.parse(String.valueOf(body.get("lessonDate")));
            LocalTime start = LocalTime.parse(String.valueOf(body.get("startTime")));
            LocalTime end = LocalTime.parse(String.valueOf(body.get("endTime")));
            String type = body.get("lessonType") != null ? String.valueOf(body.get("lessonType")) : "REGULAR";
            if (current.getRole() == Role.MANAGER) {
                type = "TRIAL"; // менеджер назначает только пробные
            }
            Long slotId = body.get("availabilitySlotId") != null
                    ? ((Number) body.get("availabilitySlotId")).longValue()
                    : null;

            Lesson created = lessonService.createLesson(studentId, date, start, end, type, slotId);
            JsonUtil.write(resp, HttpServletResponse.SC_CREATED, created);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        String path = req.getPathInfo();
        if (path == null || path.length() <= 1) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректный адрес");
            return;
        }
        String[] parts = path.substring(1).split("/");
        if (parts.length < 2) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Укажите действие: reschedule или status");
            return;
        }
        try {
            User current = (User) req.getSession(false).getAttribute("user");
            if (current.getRole() == Role.MANAGER) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Менеджер не может изменять занятия");
                return;
            }
            Long id = Long.parseLong(parts[0]);
            Lesson existing = lessonDao.findById(id);
            if (existing == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Занятие не найдено");
                return;
            }
            if (current.getRole() == Role.TUTOR && !current.getId().equals(existing.getTutorId())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Чужое занятие");
                return;
            }
            String action = parts[1];
            @SuppressWarnings("unchecked")
            Map<String, String> body = JsonUtil.read(req, Map.class);

            if ("reschedule".equals(action)) {
                Lesson updated = lessonService.reschedule(
                        id,
                        LocalDate.parse(body.get("lessonDate")),
                        LocalTime.parse(body.get("startTime")),
                        LocalTime.parse(body.get("endTime"))
                );
                JsonUtil.write(resp, HttpServletResponse.SC_OK, updated);
            } else if ("status".equals(action)) {
                Lesson updated = lessonService.updateStatus(id, body.get("status"));
                JsonUtil.write(resp, HttpServletResponse.SC_OK, updated);
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Неизвестное действие");
            }
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    private Long parseLong(String v) {
        return (v == null || v.isBlank()) ? null : Long.parseLong(v);
    }
}