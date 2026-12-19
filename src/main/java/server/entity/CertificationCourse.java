package server.entity;

import java.time.LocalDateTime;

public class CertificationCourse extends TrainingCourse {

    public CertificationCourse(
            long id,
            String title,
            long instructorId,
            int capacity,
            LocalDateTime registrationStart,
            LocalDateTime registrationEnd,
            LocalDateTime startDate,
            LocalDateTime endDate,
            boolean certificateAccredited) {

        super(id, title, instructorId, capacity,
                registrationStart, registrationEnd,
                startDate, endDate, certificateAccredited);
    }

    @Override
    public String getCourseType() {
        return "CERTIFICATION_COURSE";
    }
}