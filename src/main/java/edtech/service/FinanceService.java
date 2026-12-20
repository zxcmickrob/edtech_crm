package edtech.service;

import edtech.config.DbConfig;
import edtech.dao.PaymentDao;
import edtech.dao.PayoutDao;
import edtech.model.Payment;
import edtech.model.Payout;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDateTime;

public class FinanceService {
    private final PaymentDao paymentDao = new PaymentDao();
    private final PayoutDao payoutDao = new PayoutDao();

    // Подтверждение чека и смена статуса занятия на PAID
    public void confirmPayment(Long paymentId) throws SQLException {
        Payment p = paymentDao.findById(paymentId);
        if (p == null) {
            throw new IllegalArgumentException("Платёж не найден");
        }
        if (!"PENDING".equals(p.getStatus())) {
            throw new IllegalArgumentException("Платёж уже обработан");
        }
        try (Connection conn = DbConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                paymentDao.updateStatus(conn, paymentId, "CONFIRMED");
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE lessons SET status = 'PAID', price_total = ? WHERE id = ?")) {
                    ps.setBigDecimal(1, p.getAmount());
                    ps.setLong(2, p.getLessonId());
                    ps.executeUpdate();
                }
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }

    public void rejectPayment(Long paymentId) throws SQLException {
        rejectPayment(paymentId, null);
    }

    public void rejectPayment(Long paymentId, String rejectReason) throws SQLException {
        Payment p = paymentDao.findById(paymentId);
        if (p == null) {
            throw new IllegalArgumentException("Платёж не найден");
        }
        if (!"PENDING".equals(p.getStatus())) {
            throw new IllegalArgumentException("Платёж уже обработан");
        }
        String cleanReason = (rejectReason != null && !rejectReason.isBlank()) ? rejectReason.trim() : null;
        try (Connection conn = DbConfig.getConnection()) {
            paymentDao.updateStatus(conn, paymentId, "REJECTED", cleanReason);
        }
    }

    // Выплата зарплаты
    public Payout paySalary(Long tutorId, Long directorId) throws SQLException {
        try (Connection conn = DbConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                BigDecimal amount;
                int count;
                String sql = """
                        SELECT COUNT(*) AS cnt, COALESCE(SUM(tutor_share), 0) AS total
                        FROM lessons
                        WHERE tutor_id = ? AND status = 'PAID' AND payout_id IS NULL
                        """;
                try (PreparedStatement ps = conn.prepareStatement(sql)) {
                    ps.setLong(1, tutorId);
                    try (ResultSet rs = ps.executeQuery()) {
                        rs.next();
                        count = rs.getInt("cnt");
                        amount = rs.getBigDecimal("total");
                    }
                }
                if (count == 0 || amount.compareTo(BigDecimal.ZERO) <= 0) {
                    throw new IllegalArgumentException("Нет подтверждённых занятий к выплате");
                }

                Payout payout = new Payout();
                payout.setTutorId(tutorId);
                payout.setDirectorId(directorId);
                payout.setAmount(amount);
                payout.setLessonsCount(count);
                payout.setPaidAt(LocalDateTime.now());

                payoutDao.create(conn, payout);
                payoutDao.attachUnpaidLessons(conn, tutorId, payout.getId());
                conn.commit();
                return payout;
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
    }
}