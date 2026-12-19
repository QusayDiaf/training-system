package server.entity;

import java.time.LocalDateTime;

                // Add-By-Diaf | 2026-12-19 //
public class TechnicalWorkshop extends TrainingCourse {

    public TechnicalWorkshop(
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
        return "TECHNICAL_WORKSHOP";
    }
}