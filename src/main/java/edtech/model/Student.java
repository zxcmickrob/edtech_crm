package edtech.model;

import java.math.BigDecimal;

public class Student {
    private Long id;
    private String fullName;
    private String grade;
    private String contactPerson;
    private String phone;
    private String telegram;
    private BigDecimal studentRate;
    private BigDecimal tutorRate;
    private Long tutorId;
    private Long managerId;
    private String comment;
    private String status;

    public Student() {}

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getFullName() { return fullName; }
    public void setFullName(String fullName) { this.fullName = fullName; }

    public String getGrade() { return grade; }
    public void setGrade(String grade) { this.grade = grade; }

    public String getContactPerson() { return contactPerson; }
    public void setContactPerson(String contactPerson) { this.contactPerson = contactPerson; }

    public String getPhone() { return phone; }
    public void setPhone(String phone) { this.phone = phone; }

    public String getTelegram() { return telegram; }
    public void setTelegram(String telegram) { this.telegram = telegram; }

    public BigDecimal getStudentRate() { return studentRate; }
    public void setStudentRate(BigDecimal studentRate) { this.studentRate = studentRate; }

    public BigDecimal getTutorRate() { return tutorRate; }
    public void setTutorRate(BigDecimal tutorRate) { this.tutorRate = tutorRate; }

    public Long getTutorId() { return tutorId; }
    public void setTutorId(Long tutorId) { this.tutorId = tutorId; }

    public Long getManagerId() { return managerId; }
    public void setManagerId(Long managerId) { this.managerId = managerId; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
}