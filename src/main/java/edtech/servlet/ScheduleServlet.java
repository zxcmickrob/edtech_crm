package edtech.servlet;

import edtech.dao.ScheduleDao;
import edtech.dao.StudentDao;
import edtech.model.Role;
import edtech.model.Schedule;
import edtech.model.Student;
import edtech.model.User;
import edtech.service.LessonService;
import edtech.util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.LocalTime;
import java.util.List;
import java.util.Map;

@WebServlet("/api/schedules/*")
public class ScheduleServlet extends HttpServlet {
    private final ScheduleDao scheduleDao = new ScheduleDao();
    private final StudentDao studentDao = new StudentDao();
    private final LessonService lessonService = new LessonService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        try {
            Long studentId = parseLong(req.getParameter("studentId"));
            Long tutorId = current.getRole() == Role.TUTOR
                    ? current.getId()
                    : parseLong(req.getParameter("tutorId"));
            List<Schedule> list = scheduleDao.findAll(studentId, tutorId);
            JsonUtil.write(resp, HttpServletResponse.SC_OK, list);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() == Role.MANAGER) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Менеджер не задаёт постоянное расписание");
            return;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> body = JsonUtil.read(req, Map.class);
            Long studentId = ((Number) body.get("studentId")).longValue();
            if (current.getRole() == Role.TUTOR) {
                Student st = studentDao.findById(studentId);
                if (st == null || !current.getId().equals(st.getTutorId())) {
                    JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Можно настраивать расписание только своим ученикам");
                    return;
                }
            }
            int dayOfWeek = ((Number) body.get("dayOfWeek")).intValue();
            LocalTime start = LocalTime.parse(String.valueOf(body.get("startTime")));
            LocalTime end = LocalTime.parse(String.valueOf(body.get("endTime")));

            Schedule created = lessonService.addRecurringSchedule(studentId, dayOfWeek, start, end);
            JsonUtil.write(resp, HttpServletResponse.SC_CREATED, created);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doDelete(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() == Role.MANAGER) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Доступ запрещён");
            return;
        }
        Long id = parsePathId(req.getPathInfo());
        if (id == null) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректный ID");
            return;
        }
        try {
            Schedule existing = scheduleDao.findById(id);
            if (existing == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Слот расписания не найден");
                return;
            }
            if (current.getRole() == Role.TUTOR && !current.getId().equals(existing.getTutorId())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Чужое расписание");
                return;
            }
            lessonService.deleteRecurringSchedule(id);
            JsonUtil.write(resp, HttpServletResponse.SC_OK, Map.of("status", "deleted"));
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    private Long parseLong(String v) {
        return (v == null || v.isBlank()) ? null : Long.parseLong(v);
    }

    private Long parsePathId(String pathInfo) {
        if (pathInfo == null || pathInfo.length() <= 1) return null;
        try { return Long.parseLong(pathInfo.substring(1)); } catch (NumberFormatException e) { return null; }
    }
}