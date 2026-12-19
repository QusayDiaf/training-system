package server.entity;

// add-by-diaf | 2026-12-19
// Composition: الطالب عنده حساب مستخدم يحتوي على بياناته الشخصية

public class Student {

    private long id;
    private User user;
    private String studentNumber;

    public Student(long id, User user, String studentNumber) {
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