package edtech.model;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalTime;

public class Lesson {
    private Long id;
    private Long studentId;
    private Long tutorId;
    private Long scheduleId;
    private LocalDate lessonDate;
    private LocalTime startTime;
    private LocalTime endTime;
    private String lessonType;
    private String status;
    private BigDecimal priceTotal;
    private BigDecimal tutorShare;
    private Long payoutId;

    public Lesson() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getStudentId() { return studentId; }
    public void setStudentId(Long studentId) { this.studentId = studentId; }

    public Long getTutorId() { return tutorId; }
    public void setTutorId(Long tutorId) { this.tutorId = tutorId; }

    public Long getScheduleId() { return scheduleId; }
    public void setScheduleId(Long scheduleId) { this.scheduleId = scheduleId; }

    public LocalDate getLessonDate() { return lessonDate; }
    public void setLessonDate(LocalDate lessonDate) { this.lessonDate = lessonDate; }

    public LocalTime getStartTime() { return startTime; }
    public void setStartTime(LocalTime startTime) { this.startTime = startTime; }

    public LocalTime getEndTime() { return endTime; }
    public void setEndTime(LocalTime endTime) { this.endTime = endTime; }

    public String getLessonType() { return lessonType; }
    public void setLessonType(String lessonType) { this.lessonType = lessonType; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }

    public BigDecimal getPriceTotal() { return priceTotal; }
    public void setPriceTotal(BigDecimal priceTotal) { this.priceTotal = priceTotal; }

    public BigDecimal getTutorShare() { return tutorShare; }
    public void setTutorShare(BigDecimal tutorShare) { this.tutorShare = tutorShare; }

    public Long getPayoutId() { return payoutId; }
    public void setPayoutId(Long payoutId) { this.payoutId = payoutId; }

    private String studentName;
    private String studentGrade;
    private BigDecimal studentRate;
    private String tutorName;
    private String paymentStatus;
    private String paymentRejectReason;

    public String getStudentName() { return studentName; }
    public void setStudentName(String studentName) { this.studentName = studentName; }

    public String getStudentGrade() { return studentGrade; }
    public void setStudentGrade(String studentGrade) { this.studentGrade = studentGrade; }

    public BigDecimal getStudentRate() { return studentRate; }
    public void setStudentRate(BigDecimal studentRate) { this.studentRate = studentRate; }

    public String getTutorName() { return tutorName; }
    public void setTutorName(String tutorName) { this.tutorName = tutorName; }

    public String getPaymentStatus() { return paymentStatus; }
    public void setPaymentStatus(String paymentStatus) { this.paymentStatus = paymentStatus; }

    public String getPaymentRejectReason() { return paymentRejectReason; }
    public void setPaymentRejectReason(String paymentRejectReason) { this.paymentRejectReason = paymentRejectReason; }
}