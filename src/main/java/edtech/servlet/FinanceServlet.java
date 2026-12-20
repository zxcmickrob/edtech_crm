package edtech.servlet;

import edtech.dao.PaymentDao;
import edtech.dao.PayoutDao;
import edtech.model.Payout;
import edtech.model.Role;
import edtech.model.User;
import edtech.service.FinanceService;
import edtech.util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.util.Map;

@WebServlet("/api/finance/*")
public class FinanceServlet extends HttpServlet {
    private final PayoutDao payoutDao = new PayoutDao();
    private final PaymentDao paymentDao = new PaymentDao();
    private final FinanceService financeService = new FinanceService();

    @Override
    protected void doGet(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        String path = req.getPathInfo();

        try {
            if ("/income".equals(path)) {
                if (current.getRole() != Role.TUTOR) {
                    JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Раздел доходов доступен только преподавателям");
                    return;
                }
                LocalDate from = req.getParameter("from") != null
                        ? LocalDate.parse(req.getParameter("from"))
                        : LocalDate.now().with(DayOfWeek.MONDAY);
                LocalDate to = req.getParameter("to") != null
                        ? LocalDate.parse(req.getParameter("to"))
                        : from.plusDays(6);

                JsonUtil.write(resp, HttpServletResponse.SC_OK, Map.of(
                        "stats", payoutDao.getTutorIncomeStats(current.getId(), from, to),
                        "payouts", payoutDao.findHistory(current.getId()),
                        "rejectedPayments", paymentDao.findActiveRejectedByTutor(current.getId())
                ));
            } else if ("/salaries".equals(path)) {
                if (current.getRole() != Role.DIRECTOR) {
                    JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Только для директора");
                    return;
                }
                JsonUtil.write(resp, HttpServletResponse.SC_OK, Map.of(
                        "salaries", payoutDao.getPendingSalaries(),
                        "history", payoutDao.findHistory(null),
                        "reminder", payoutDao.getSalaryReminder()
                ));
            } else if ("/reminders".equals(path)) {
                if (current.getRole() != Role.DIRECTOR) {
                    JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Только для директора");
                    return;
                }
                JsonUtil.write(resp, HttpServletResponse.SC_OK, payoutDao.getSalaryReminder());
            } else {
                JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Не найден");
            }
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_INTERNAL_SERVER_ERROR, e.getMessage());
        }
    }

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp) throws IOException {
        User current = (User) req.getSession(false).getAttribute("user");
        if (current.getRole() != Role.DIRECTOR) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_FORBIDDEN, "Только директор выплачивает зарплату");
            return;
        }
        if (!"/payouts".equals(req.getPathInfo())) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_NOT_FOUND, "Не найден");
            return;
        }
        try {
            @SuppressWarnings("unchecked")
            Map<String, Object> body = JsonUtil.read(req, Map.class);
            Long tutorId = ((Number) body.get("tutorId")).longValue();
            Payout payout = financeService.paySalary(tutorId, current.getId());
            JsonUtil.write(resp, HttpServletResponse.SC_CREATED, payout);
        } catch (Exception e) {
            JsonUtil.writeError(resp, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        }
    }
}