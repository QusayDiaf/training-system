package server.entity;

import java.math.BigDecimal;
import java.time.LocalDateTime;

// add-by-diaf | 2026-12-19
// يمثل عملية تسجيل الطالب في كورس
// العلاقة بين الطالب والكورس تتم باستخدام المعرفات

public class Enrollment {

    public enum Status {
        ENROLLED,
        COMPLETED,
        CANCELLED
    }

    private long courseId;
    private long studentId;
    private Status status;
    private LocalDateTime enrolledAt;
    private BigDecimal finalScore;

    public Enrollment(long courseId, long studentId,
                      Status status, LocalDateTime enrolledAt,
                      BigDecimal finalScore) {

        this.courseId = courseId;
        this.studentId = studentId;
        this.status = status;
        this.enrolledAt = enrolledAt;
        this.finalScore = finalScore;
    }

    public long getCourseId() {
        return courseId;
    }

    public long getStudentId() {
        return studentId;
    }

    public Status getStatus() {
        return status;
    }

    public LocalDateTime getEnrolledAt() {
        return enrolledAt;
    }

    public BigDecimal getFinalScore() {
        return finalScore;
    }
}