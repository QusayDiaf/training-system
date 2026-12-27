package client.controller;

import shared.dto.*;
import java.util.List;

/** العقد بين الواجهات والسيرفر. ينفذه لاحقاً ServerConnection. */
public interface TrainingGateway {
    enum Role { STUDENT, TRAINER, ADMIN }
    record Account(long id, String fullName, String email, Role role) {}

    Account login(String email, String password) throws Exception;
    void logout() throws Exception;
    List<CourseDTO> courses() throws Exception;
    List<Long> prerequisites(long courseId) throws Exception;
    List<EnrollmentDTO> myEnrollments() throws Exception;
    int waitlistPosition(long courseId) throws Exception;
    String enroll(long courseId) throws Exception;            // ENROLLED أو WAITLISTED
    void cancel(long courseId) throws Exception;
    List<EnrollmentDTO> roster(long courseId) throws Exception;
    void grade(long courseId, long studentId, double score) throws Exception;
    void complete(long courseId, long studentId) throws Exception;
    void removeStudent(long courseId, long studentId) throws Exception;
    void saveCourse(CourseDTO course, Long prerequisiteId) throws Exception; // id=0 تعني دورة جديدة
    List<Account> users() throws Exception;
    void changeRole(long userId, Role role) throws Exception;
}
