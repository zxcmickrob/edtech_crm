package edtech.service;

import edtech.config.DbConfig;
import edtech.dao.AvailabilityDao;
import edtech.dao.LessonDao;
import edtech.dao.ScheduleDao;
import edtech.dao.StudentDao;
import edtech.model.Availability;
import edtech.model.Lesson;
import edtech.model.Schedule;
import edtech.model.Student;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.temporal.TemporalAdjusters;

public class LessonService {
    private final LessonDao lessonDao = new LessonDao();
    private final StudentDao studentDao = new StudentDao();
    private final ScheduleDao scheduleDao = new ScheduleDao();
    private final AvailabilityDao availabilityDao = new AvailabilityDao();

    public Schedule addRecurringSchedule(Long studentId, int dayOfWeek, LocalTime start, LocalTime end)
            throws SQLException {
        if (dayOfWeek < 1 || dayOfWeek > 7 || !start.isBefore(end)) {
            throw new IllegalArgumentException("Некорректный день недели или время");
        }
        Student student = studentDao.findById(studentId);
        if (student == null) {
            throw new IllegalArgumentException("Ученик не найден");
        }
        if (!"ACTIVE".equals(student.getStatus())) {
            throw new IllegalArgumentException("Постоянное расписание можно настроить только постоянному ученику");
        }
        if (scheduleDao.hasOverlap(student.getTutorId(), dayOfWeek, start, end)) {
            throw new IllegalArgumentException("На этот день и время у репетитора уже задано постоянное расписание");
        }

        Schedule schedule = new Schedule();
        schedule.setStudentId(studentId);
        schedule.setTutorId(student.getTutorId());
        schedule.setDayOfWeek(dayOfWeek);
        schedule.setStartTime(start);
        schedule.setEndTime(end);

        // Сохраняем шаблон и генерируем плановые занятия на год вперёд в одной транзакции
        LocalDate firstDate = LocalDate.now()
                .with(TemporalAdjusters.nextOrSame(DayOfWeek.of(dayOfWeek)));
        BigDecimal price = calcAmount(student.getStudentRate(), start, end);
        BigDecimal share = calcAmount(student.getTutorRate(), start, end);

        try (Connection conn = DbConfig.getConnection()) {
            conn.setAutoCommit(false);
            try {
                scheduleDao.create(conn, schedule);
                for (int week = 0; week < 52; week++) {
                    LocalDate date = firstDate.plusWeeks(week);
                    if (!lessonDao.hasOverlap(conn, student.getTutorId(), date, start, end, null)) {
                        Lesson l = new Lesson();
                        l.setStudentId(studentId);
                        l.setTutorId(student.getTutorId());
                        l.setScheduleId(schedule.getId());
                        l.setLessonDate(date);
                        l.setStartTime(start);
                        l.setEndTime(end);
                        l.setLessonType("REGULAR");
                        l.setStatus("PLANNED");
                        l.setPriceTotal(price);
                        l.setTutorShare(share);
                        lessonDao.create(conn, l);
                    }
                }
                conn.commit();
            } catch (Exception e) {
                conn.rollback();
                throw e;
            }
        }
        return schedule;
    }

    public void deleteRecurringSchedule(Long scheduleId) throws SQLException {
        lessonDao.deleteFuturePlannedBySchedule(scheduleId);
        scheduleDao.delete(scheduleId);
    }

    public Lesson createLesson(Long studentId, LocalDate date, LocalTime start, LocalTime end,
                               String lessonType, Long availabilitySlotId) throws SQLException {
        if (!start.isBefore(end)) {
            throw new IllegalArgumentException("Время начала должно быть раньше окончания");
        }
        Student student = studentDao.findById(studentId);
        if (student == null) {
            throw new IllegalArgumentException("Ученик не найден");
        }
        if (lessonDao.hasOverlap(student.getTutorId(), date, start, end, null)) {
            throw new IllegalArgumentException("На это время у репетитора уже стоит занятие");
        }

        boolean isTrial = "TRIAL".equalsIgnoreCase(lessonType);
        if (isTrial) {
            if (!"TRIAL".equals(student.getStatus())) {
                throw new IllegalArgumentException("Пробное занятие можно назначить только ученику в статусе «Пробный»");
            }
            if (lessonDao.hasPlannedTrial(studentId)) {
                throw new IllegalArgumentException("У этого ученика уже назначено пробное занятие");
            }
        } else if (!"ACTIVE".equals(student.getStatus())) {
            throw new IllegalArgumentException("Обычное занятие можно назначить только постоянному ученику");
        }

        Lesson l = new Lesson();
        l.setStudentId(studentId);
        l.setTutorId(student.getTutorId());
        l.setLessonDate(date);
        l.setStartTime(start);
        l.setEndTime(end);
        l.setLessonType(isTrial ? "TRIAL" : "REGULAR");
        l.setStatus("PLANNED");
        l.setPriceTotal(isTrial ? BigDecimal.ZERO : calcAmount(student.getStudentRate(), start, end));
        l.setTutorShare(isTrial ? BigDecimal.ZERO : calcAmount(student.getTutorRate(), start, end));

        // Если занятие ставится в свободное окно, бронируем слот и создаём урок в одной транзакции
        if (availabilitySlotId != null) {
            Availability slot = availabilityDao.findById(availabilitySlotId);
            if (slot == null || slot.isBooked()) {
                throw new IllegalArgumentException("Свободное окно уже занято или не найдено");
            }
            if (!slot.getTutorId().equals(student.getTutorId())) {
                throw new IllegalArgumentException("Выбранный ученик закреплён за другим репетитором");
            }
            if (!slot.getSlotDate().equals(date)
                    || start.isBefore(slot.getStartTime())
                    || end.isAfter(slot.getEndTime())) {
                throw new IllegalArgumentException("Дата и время занятия должны входить в выбранное свободное окно");
            }
            try (Connection conn = DbConfig.getConnection()) {
                conn.setAutoCommit(false);
                try {
                    // Оставляем свободными части длинного окна (до и после пробного)
                    if (slot.getStartTime().isBefore(start)) {
                        Availability before = new Availability();
                        before.setTutorId(slot.getTutorId());
                        before.setSlotDate(slot.getSlotDate());
                        before.setStartTime(slot.getStartTime());
                        before.setEndTime(start);
                        availabilityDao.create(conn, before);
                    }
                    if (end.isBefore(slot.getEndTime())) {
                        Availability after = new Availability();
                        after.setTutorId(slot.getTutorId());
                        after.setSlotDate(slot.getSlotDate());
                        after.setStartTime(end);
                        after.setEndTime(slot.getEndTime());
                        availabilityDao.create(conn, after);
                    }
                    availabilityDao.bookSlot(conn, availabilitySlotId, start, end);
                    lessonDao.create(conn, l);
                    conn.commit();
                } catch (Exception e) {
                    conn.rollback();
                    throw e;
                }
            }
        } else {
            lessonDao.create(l);
        }
        return lessonDao.findById(l.getId());
    }

    public Lesson reschedule(Long lessonId, LocalDate newDate, LocalTime newStart, LocalTime newEnd)
            throws SQLException {
        if (!newStart.isBefore(newEnd)) {
            throw new IllegalArgumentException("Некорректный интервал времени");
        }
        Lesson existing = lessonDao.findById(lessonId);
        if (existing == null) {
            throw new IllegalArgumentException("Занятие не найдено");
        }
        if (!"PLANNED".equals(existing.getStatus())) {
            throw new IllegalArgumentException("Переносить можно только запланированное занятие");
        }
        if (lessonDao.hasOverlap(existing.getTutorId(), newDate, newStart, newEnd, lessonId)) {
            throw new IllegalArgumentException("На выбранное время уже есть другое занятие");
        }

        Student student = studentDao.findById(existing.getStudentId());
        boolean isTrial = "TRIAL".equals(existing.getLessonType());
        BigDecimal price = isTrial ? BigDecimal.ZERO : calcAmount(student.getStudentRate(), newStart, newEnd);
        BigDecimal share = isTrial ? BigDecimal.ZERO : calcAmount(student.getTutorRate(), newStart, newEnd);

        lessonDao.reschedule(lessonId, newDate, newStart, newEnd, price, share);
        return lessonDao.findById(lessonId);
    }

    public Lesson updateStatus(Long lessonId, String status) throws SQLException {
        if (!"COMPLETED".equals(status) && !"CANCELLED".equals(status)) {
            throw new IllegalArgumentException("Допустимы статусы COMPLETED или CANCELLED");
        }
        Lesson existing = lessonDao.findById(lessonId);
        if (existing == null) {
            throw new IllegalArgumentException("Занятие не найдено");
        }
        if (!"PLANNED".equals(existing.getStatus())) {
            throw new IllegalArgumentException("Статус можно изменить только у запланированного занятия");
        }
        if ("TRIAL".equals(existing.getLessonType()) && "COMPLETED".equals(status)) {
            throw new IllegalArgumentException("Итог пробного занятия отмечается через согласие или отказ");
        }
        lessonDao.updateStatus(lessonId, status);
        return lessonDao.findById(lessonId);
    }

    public String handleTrialResult(Long lessonId, String decision) throws SQLException {
        Lesson lesson = lessonDao.findById(lessonId);
        if (lesson == null || !"TRIAL".equals(lesson.getLessonType())) {
            throw new IllegalArgumentException("Пробное занятие не найдено");
        }
        if (!"PLANNED".equals(lesson.getStatus())) {
            throw new IllegalArgumentException("Пробное занятие уже обработано");
        }
        if ("REJECTED".equalsIgnoreCase(decision)) {
            Student student = studentDao.findById(lesson.getStudentId());
            if (student != null && "TRIAL".equals(student.getStatus())) {
                // Удаляем карточку пробного ученика
                studentDao.delete(lesson.getStudentId());
            } else {
                // Страховка: не удаляем карточку, если статус уже сменился на ACTIVE
                lessonDao.updateStatus(lessonId, "CANCELLED");
            }
            // Если дата ещё не прошла, возвращаем свободное окно репетитору
            if (!lesson.getLessonDate().isBefore(LocalDate.now())) {
                availabilityDao.unbookMatchingSlot(
                        lesson.getTutorId(), lesson.getLessonDate(), lesson.getStartTime(), lesson.getEndTime());
            }
            return "REJECTED";
        } else if ("ACCEPTED".equalsIgnoreCase(decision)) {
            studentDao.updateStatus(lesson.getStudentId(), "ACTIVE");
            lessonDao.updateStatus(lessonId, "COMPLETED");
            return "ACCEPTED";
        } else {
            throw new IllegalArgumentException("Укажите decision: ACCEPTED или REJECTED");
        }
    }

    private BigDecimal calcAmount(BigDecimal hourlyRate, LocalTime start, LocalTime end) {
        long minutes = Duration.between(start, end).toMinutes();
        BigDecimal hours = BigDecimal.valueOf(minutes)
                .divide(BigDecimal.valueOf(60), 4, RoundingMode.HALF_UP);
        return hourlyRate.multiply(hours).setScale(2, RoundingMode.HALF_UP);
    }
}