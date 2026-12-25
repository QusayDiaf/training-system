package server.entity;

// add-by-diaf | 2026-12-19
// Composition: الطالب عنده حساب مستخدم يحتوي على بياناته الشخصية

public class Student {

    private final long id;
    private final User user;
    private final String studentNumber;

    public Student(long id, User user, String studentNumber) {
        if (id <= 0 || user == null || studentNumber == null
                || studentNumber.codePointCount(0, studentNumber.length()) > 30) {
            throw new IllegalArgumentException("Invalid student data");
        }
        this.id = id;
        this.user = user;
        this.studentNumber = studentNumber;
    }

    public long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getStudentNumber() {
        return studentNumber;
    }
}
