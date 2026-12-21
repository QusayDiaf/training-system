package shared.dto;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDateTime;

// add-by-diaf | 2026-12-19
// نقل بيانات الكورس بين السيرفر والكلاينت
// يستخدم لنوعي TechnicalWorkshop و CertificationCourse
// لانه مداير course_type
public record CourseDTO(
        long id,
        String title,
        String courseType,
        long instructorId,
        String instructorName,
        int capacity,
        int availableSeats,
        LocalDateTime registrationStart,
        LocalDateTime registrationEnd,
        LocalDateTime startDate,
        LocalDateTime endDate,
        boolean certificateAccredited,
        boolean registrationOpen
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}