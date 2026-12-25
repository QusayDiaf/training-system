package server;

import org.junit.jupiter.api.Test;
import server.entity.*;
import server.mapper.*;
import shared.dto.*;

import java.io.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class ModelTest {
    private final LocalDateTime t = LocalDateTime.of(2026, 12, 20, 10, 0);

    @Test
    void accountIdsAndSerialization() throws Exception {
        String hash = UUID.randomUUID().toString();
        User user = new User(15, "سالم", "علي", "s@example.org", hash);
        StudentDTO dto = StudentMapper.toDTO(new Student(7, user, "S7"));
        assertEquals(7, dto.id());
        assertEquals(15, dto.user().id());
        assertEquals(user.getFullName(), dto.user().fullName());
        assertEquals("S7", dto.studentNumber());
        assertNull(new Instructor(9, user, null).getSpecialization());
        assertFalse(roundTrip(dto).contains(hash));
        assertThrows(IllegalArgumentException.class, () -> new Student(1, user, "a".repeat(31)));
        assertThrows(IllegalArgumentException.class, () -> new Instructor(1, user, "a".repeat(121)));
        assertThrows(IllegalArgumentException.class, () -> new User(1, " ", "A", "B", hash));
    }

    @Test
    void courseTypesAndBoundaries() throws Exception {
        TrainingCourse workshop = new TechnicalWorkshop(1,"Java",9,2,t,t.plusHours(1),
                t.plusHours(1),t.plusDays(1),false);
        CourseDTO open = CourseMapper.toDTO(workshop,"Ali",0,t);
        assertTrue(open.registrationOpen());
        assertEquals(0, open.availableSeats());
        assertEquals("TECHNICAL_WORKSHOP",open.courseType());
        assertFalse(workshop.isRegistrationOpen(t.minusNanos(1)));
        assertFalse(workshop.isRegistrationOpen(t.plusHours(1)));
        TrainingCourse cert = new CertificationCourse(2,"DB",9,2,t,t.plusHours(1),
                t.plusDays(1),t.plusDays(2),true);
        CourseDTO dto = CourseMapper.toDTO(cert,"Ali",2,t);
        assertEquals("CERTIFICATION_COURSE",dto.courseType());
        assertTrue(dto.certificateAccredited());
        roundTrip(dto);
        assertThrows(IllegalArgumentException.class, () -> new TechnicalWorkshop(1,"x",1,0,t,t,t,t,false));
        assertThrows(IllegalArgumentException.class, () -> new TechnicalWorkshop(1,"x",1,1,t,t,t,t,false));
    }

    @Test
    void scoreAndStatus() throws Exception {
        for (Enrollment.Status status : Enrollment.Status.values()) {
            for (BigDecimal score : new BigDecimal[]{null, BigDecimal.ZERO, new BigDecimal("87.25"), BigDecimal.TEN.pow(2)}) {
                EnrollmentDTO dto = EnrollmentMapper.toDTO(new Enrollment(21,7,status,t,score),"Java","Ali");
                assertEquals(status.name(),dto.status());
                assertEquals(score,dto.finalScore());
                assertEquals(t,dto.enrolledAt());
                roundTrip(dto);
            }
        }
        for (String invalid : new String[]{"-0.01","100.01","1.234"}) {
            assertThrows(IllegalArgumentException.class, () -> Enrollment.validateScore(new BigDecimal(invalid)));
        }
    }

    private String roundTrip(Serializable dto) throws Exception {
        assertEquals(1L, ObjectStreamClass.lookup(dto.getClass()).getSerialVersionUID());
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (var out = new ObjectOutputStream(bytes)) {
            out.writeObject(dto);
        }
        try (var in = new ObjectInputStream(new ByteArrayInputStream(bytes.toByteArray()))) {
            assertEquals(dto,in.readObject());
        }
        return bytes.toString(java.nio.charset.StandardCharsets.UTF_8);
    }
}
