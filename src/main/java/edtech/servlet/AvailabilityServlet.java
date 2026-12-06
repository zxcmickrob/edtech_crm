package edtech.servlet;

import edtech.dao.AvailabilityDao;
import edtech.dao.LessonDao;
import edtech.model.Availability;
import edtech.model.Role;
import edtech.model.User;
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

@WebServlet("/api/availability/*")
public class AvailabilityServlet extends HttpServlet {
    private final AvailabilityDao availabilityDao = new AvailabilityDao();
    private final LessonDao lessonDao = new LessonDao();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        try {
            LocalDate from = LocalDate.parse(req.getParameter("from"));
            LocalDate to = LocalDate.parse(req.getParameter("to"));
            Long tutorId = current.getRole() == Role.TUTOR
                    ? current.getId()
                    : parseLong(req.getParameter("tutorId"));
            List<Availability> slots = availabilityDao.findAvailable(from, to, tutorId);
            JsonUtil.write(resp, HttpServletResponse.SC_OK, slots);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Укажите from и to (YYYY-MM-DD)");
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() == Role.MANAGER) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Менеджер не может создавать окна репетиторов");
            return;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> body = JsonUtil.read(req, Map.class);
            LocalDate date = LocalDate.parse(String.valueOf(body.get("slotDate")));
            LocalTime start = LocalTime.parse(String.valueOf(body.get("startTime")));
            LocalTime end = LocalTime.parse(String.valueOf(body.get("endTime")));
            if (!start.isBefore(end)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректный интервал времени");
                return;
            }
            Long tutorId = current.getRole() == Role.TUTOR
                    ? current.getId()
                    : ((Number) body.get("tutorId")).longValue();

            if (lessonDao.hasOverlap(tutorId, date, start, end, null)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "В это время уже стоит занятие");
                return;
            }
            if (availabilityDao.hasOverlap(tutorId, date, start, end)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Окно пересекается с другим свободным окном");
                return;
            }

            Availability slot = new Availability();
            slot.setTutorId(tutorId);
            slot.setSlotDate(date);
            slot.setStartTime(start);
            slot.setEndTime(end);
            availabilityDao.create(slot);
            JsonUtil.write(resp, HttpServletResponse.SC_CREATED, slot);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() == Role.MANAGER) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Менеджер не может изменять окна репетиторов");
            return;
        }
        Long id = parsePathId(req.getPathInfo());
        if (id == null) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректный ID");
            return;
        }
        try {
            Availability existing = availabilityDao.findById(id);
            if (existing == null || existing.isBooked()) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Свободное окно не найдено");
                return;
            }
            if (current.getRole() == Role.TUTOR && !current.getId().equals(existing.getTutorId())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Чужое окно");
                return;
            }

            @SuppressWarnings("unchecked")
            Map<String, Object> body = JsonUtil.read(req, Map.class);
            LocalDate date = LocalDate.parse(String.valueOf(body.get("slotDate")));
            LocalTime start = LocalTime.parse(String.valueOf(body.get("startTime")));
            LocalTime end = LocalTime.parse(String.valueOf(body.get("endTime")));
            if (!start.isBefore(end)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Время начала должно быть раньше окончания");
                return;
            }
            if (lessonDao.hasOverlap(existing.getTutorId(), date, start, end, null)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "В это время уже стоит занятие");
                return;
            }
            if (availabilityDao.hasOverlap(existing.getTutorId(), date, start, end, id)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Окно пересекается с другим свободным окном");
                return;
            }

            availabilityDao.update(id, date, start, end);
            JsonUtil.write(resp, HttpServletResponse.SC_OK, availabilityDao.findById(id));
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
            Availability slot = availabilityDao.findById(id);
            if (slot == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Окно не найдено");
                return;
            }
            if (current.getRole() == Role.TUTOR && !current.getId().equals(slot.getTutorId())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Чужое окно");
                return;
            }
            availabilityDao.delete(id);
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