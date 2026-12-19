package server.mapper;

import server.entity.Enrollment;
import shared.dto.EnrollmentDTO;

// add-by-diaf | 2026-12-19
// تحويل بيانات تسجيل الطالب في الكورس إلى EnrollmentDTO

public class EnrollmentMapper {

    public static EnrollmentDTO toDTO(
            Enrollment enrollment,
            String courseTitle,
            String studentName) {

        return new EnrollmentDTO(
                enrollment.getCourseId(),
                courseTitle,
                enrollment.getStudentId(),
                studentName,
                enrollment.getStatus().name(),
                enrollment.getEnrolledAt(),
                enrollment.getFinalScore()
        );
    }
}