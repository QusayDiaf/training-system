package client.controller;

import shared.dto.*;
import java.util.*;

/** Client boundary. Profile identifiers are independent of the login identifier. */
public interface TrainingGateway {
    enum Role { STUDENT, TRAINER, ADMIN }

    record Account(long id, String fullName, String email, Long studentId, Long instructorId, boolean admin) {
        public Set<Role> roles() {
            var roles = EnumSet.noneOf(Role.class);
            if (studentId != null) roles.add(Role.STUDENT);
            if (instructorId != null) roles.add(Role.TRAINER);
            if (admin) roles.add(Role.ADMIN);
            return roles;
        }
    }

    void registerStudent(StudentRegistration data, char[] password) throws Exception;
    void createAccount(StudentRegistration data, char[] password, Role role) throws Exception;
    Account login(String email, String password) throws Exception;
    void logout() throws Exception;
    List<CourseDTO> courses() throws Exception;
    List<Long> prerequisites(long courseId) throws Exception;
    List<EnrollmentDTO> myEnrollments() throws Exception;
    int waitlistPosition(long courseId) throws Exception;
    String enroll(long courseId) throws Exception;
    void cancel(long courseId) throws Exception;
    List<EnrollmentDTO> roster(long courseId) throws Exception;
    void grade(long courseId, long studentId, double score) throws Exception;
    void complete(long courseId, long studentId) throws Exception;
    void removeStudent(long courseId, long studentId) throws Exception;
    void saveCourse(CourseDTO course, Set<Long> prerequisites) throws Exception;
    List<Account> users() throws Exception;
    void changeRoles(long userId, Set<Role> roles) throws Exception;
}
