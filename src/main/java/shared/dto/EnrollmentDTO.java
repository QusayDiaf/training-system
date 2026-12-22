package shared.dto;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.time.LocalDateTime;

// add-by-diaf | 2026-12-19
// نقل بيانات تسجيل الطالب في الكورس
// بين السيرفر والكلاينت

public record EnrollmentDTO(
        long courseId,
        String courseTitle,
        long studentId,
        String studentName,
        String status,
        LocalDateTime enrolledAt,
        BigDecimal finalScore
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}