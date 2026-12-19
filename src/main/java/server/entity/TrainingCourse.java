package server.entity;

import java.time.LocalDateTime;
import java.util.Objects;

                // Add-By-Diaf | 2026-12-19 //
// abstract class for training course to apply the inheritance //

public abstract class TrainingCourse {

    private final long id;
    private final String title;
    private final long instructorId;
    private final int capacity;
    private final LocalDateTime registrationStart;
    private final LocalDateTime registrationEnd;
    private final LocalDateTime startDate;
    private final LocalDateTime endDate;
    private final boolean certificateAccredited;

    protected TrainingCourse(
            long id,
            String title,
            long instructorId,
            int capacity,
            LocalDateTime registrationStart,
            LocalDateTime registrationEnd,
            LocalDateTime startDate,
            LocalDateTime endDate,
            boolean certificateAccredited) {

        if (title == null || title.isBlank()
                || title.codePointCount(0, title.length()) > 150) {
            throw new IllegalArgumentException(
                    "Title must contain 1 to 150 characters.");
        }

        if (capacity <= 0) {
            throw new IllegalArgumentException(
                    "Capacity must be positive number.");
        }

        this.registrationStart =
                Objects.requireNonNull(registrationStart);

        this.registrationEnd =
                Objects.requireNonNull(registrationEnd);

        this.startDate = Objects.requireNonNull(startDate);
        this.endDate = Objects.requireNonNull(endDate);

        if (!registrationStart.isBefore(registrationEnd)
                || registrationEnd.isAfter(startDate)
                || !startDate.isBefore(endDate)) {

            throw new IllegalArgumentException(
                    "Invalid registration or course dates.");
        }

        this.id = id;
        this.title = title;
        this.instructorId = instructorId;
        this.capacity = capacity;
        this.certificateAccredited = certificateAccredited;
    }

    public abstract String getCourseType();

    public boolean isRegistrationOpen(LocalDateTime now) {
        return !now.isBefore(registrationStart)
                && now.isBefore(registrationEnd);
    }

    public long getId() {
        return id;
    }

    public String getTitle() {
        return title;
    }

    public long getInstructorId() {
        return instructorId;
    }

    public int getCapacity() {
        return capacity;
    }

    public LocalDateTime getRegistrationStart() {
        return registrationStart;
    }

    public LocalDateTime getRegistrationEnd() {
        return registrationEnd;
    }

    public LocalDateTime getStartDate() {
        return startDate;
    }

    public LocalDateTime getEndDate() {
        return endDate;
    }

    public boolean isCertificateAccredited() {
        return certificateAccredited;
    }
}