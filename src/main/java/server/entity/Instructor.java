package server.entity;

// add-by-diaf | 2026-12-19
// Composition: الأستاذ عنده حساب مستخدم يحتوي على بياناته الشخصية

public class Instructor {

    private long id;
    private User user;
    private String specialization;

    public Instructor(long id, User user, String specialization) {
        this.id = id;
        this.user = user;
        this.specialization = specialization;
    }

    public long getId() {
        return id;
    }

    public User getUser() {
        return user;
    }

    public String getSpecialization() {
        return specialization;
    }
}