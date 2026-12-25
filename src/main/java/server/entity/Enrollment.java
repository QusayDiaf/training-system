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

    private final long courseId;
    private final long studentId;
    private final Status status;
    private final LocalDateTime enrolledAt;
    private final BigDecimal finalScore;

    public Enrollment(long courseId, long studentId,
                      Status status, LocalDateTime enrolledAt,
                      BigDecimal finalScore) {

        if (courseId <= 0 || studentId <= 0 || status == null || enrolledAt == null) {
            throw new IllegalArgumentException("Invalid enrollment data");
        }
        validateScore(finalScore);
        this.courseId = courseId;
        this.studentId = studentId;
        this.status = status;
        this.enrolledAt = enrolledAt;
        this.finalScore = finalScore;
    }

    public static void validateScore(BigDecimal score) {
        if (score != null && (score.signum() < 0 || score.compareTo(BigDecimal.valueOf(100)) > 0
                || score.stripTrailingZeros().scale() > 2)) {
            throw new IllegalArgumentException("الدرجة بين 0 و100 وبدقة منزلتين عشريتين.");
        }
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
