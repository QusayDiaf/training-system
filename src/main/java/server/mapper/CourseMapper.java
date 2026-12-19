package server.mapper;

import server.entity.TrainingCourse;
import shared.dto.CourseDTO;
import java.time.LocalDateTime;

// add-by-diaf | 2026-12-19
// تحويل TrainingCourse إلى CourseDTO
// يدعم TechnicalWorkshop و CertificationCourse باستخدام Polymorphism

public class CourseMapper {

    public static CourseDTO toDTO(
            TrainingCourse course,
            String instructorName,
            int availableSeats,
            LocalDateTime now) {

        return new CourseDTO(
                course.getId(),
                course.getTitle(),
                course.getCourseType(),
                course.getInstructorId(),
                instructorName,
                course.getCapacity(),
                availableSeats,
                course.getRegistrationStart(),
                course.getRegistrationEnd(),
                course.getStartDate(),
                course.getEndDate(),
                course.isCertificateAccredited(),
                course.isRegistrationOpen(now)
        );
    }
}