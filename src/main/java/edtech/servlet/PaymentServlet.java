package edtech.servlet;

import edtech.dao.LessonDao;
import edtech.dao.PaymentDao;
import edtech.model.Lesson;
import edtech.model.Payment;
import edtech.model.Role;
import edtech.model.User;
import edtech.service.FinanceService;
import edtech.util.JsonUtil;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

@WebServlet("/api/payments/*")
@MultipartConfig(maxFileSize = 5 * 1024 * 1024, maxRequestSize = 6 * 1024 * 1024)
public class PaymentServlet extends HttpServlet {
    public static final Path UPLOAD_DIR = Paths.get(System.getProperty("user.home"), "edtech_uploads");
    private static final Set<String> ALLOWED_EXT = Set.of(".jpg", ".jpeg", ".png", ".webp", ".pdf");

    private final PaymentDao paymentDao = new PaymentDao();
    private final LessonDao lessonDao = new LessonDao();
    private final FinanceService financeService = new FinanceService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() != Role.DIRECTOR) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Только для директора");
            return;
        }
        try {
            String status = req.getParameter("status");
            LocalDate from = req.getParameter("from") != null
                    ? LocalDate.parse(req.getParameter("from"))
                    : LocalDate.now().with(DayOfWeek.MONDAY);
            LocalDate to = req.getParameter("to") != null
                    ? LocalDate.parse(req.getParameter("to"))
                    : from.plusDays(6);

            JsonUtil.write(resp, HttpServletResponse.SC_OK, Map.of(
                    "stats", paymentDao.getDirectorStats(from, to),
                    "payments", paymentDao.findAllWithDetails(status)
            ));
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() == Role.MANAGER) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Менеджер не загружает чеки");
            return;
        }
        try {
            Long lessonId = Long.parseLong(req.getParameter("lessonId"));
            BigDecimal amount = new BigDecimal(req.getParameter("amount"));
            if (amount.compareTo(BigDecimal.ZERO) <= 0) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Сумма должна быть больше 0");
                return;
            }
            Lesson lesson = lessonDao.findById(lessonId);
            if (lesson == null) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Занятие не найдено");
                return;
            }
            if (current.getRole() == Role.TUTOR && !current.getId().equals(lesson.getTutorId())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Чужое занятие");
                return;
            }
            if ("TRIAL".equals(lesson.getLessonType())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Пробное занятие бесплатное – чек не требуется");
                return;
            }
            if (!"COMPLETED".equals(lesson.getStatus())) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Чек можно прикрепить только к проведённому занятию");
                return;
            }
            if (paymentDao.hasActivePayment(lessonId)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_CONFLICT, "Чек по этому занятию уже отправлен или подтверждён");
                return;
            }

            Part filePart = req.getPart("file");
            if (filePart == null || filePart.getSize() == 0) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Прикрепите файл чека");
                return;
            }

            String original = Paths.get(filePart.getSubmittedFileName()).getFileName().toString();
            String ext = original.contains(".") ? original.substring(original.lastIndexOf(".")).toLowerCase() : ".jpg";
            if (!ALLOWED_EXT.contains(ext)) {
                JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Допустимые форматы чека: JPG, PNG, WEBP, PDF");
                return;
            }
            String fileName = UUID.randomUUID() + ext;

            Files.createDirectories(UPLOAD_DIR);
            Files.copy(filePart.getInputStream(), UPLOAD_DIR.resolve(fileName), StandardCopyOption.REPLACE_EXISTING);

            Payment p = new Payment();
            p.setLessonId(lessonId);
            p.setAmount(amount);
            p.setReceiptPath(fileName);
            paymentDao.create(p);

            JsonUtil.write(resp, HttpServletResponse.SC_CREATED, p);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Ошибка загрузки чека: " + e.getMessage());
        }
    }

    @Override
    protected void doPut(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() != Role.DIRECTOR) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Только директор подтверждает платежи");
            return;
        }
        String path = req.getPathInfo();
        if (path == null || path.length() <= 1) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Некорректный адрес");
            return;
        }
        String[] parts = path.substring(1).split("/");
        if (parts.length < 2) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, "Укажите confirm или reject");
            return;
        }
        try {
            Long id = Long.parseLong(parts[0]);
            if ("confirm".equals(parts[1])) {
                financeService.confirmPayment(id);
            } else if ("reject".equals(parts[1])) {
                Map<String, Object> body = JsonUtil.readMapOptional(req);
                Object rawReason = body.get("reason");
                String reason = rawReason != null ? String.valueOf(rawReason) : null;
                financeService.rejectPayment(id, reason);
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Неизвестное действие");
                return;
            }
            JsonUtil.write(resp, HttpServletResponse.SC_OK, Map.of("status", "ok"));
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }
}