package server.entity;

// add-by-diaf | 2026-12-19
// Composition: الأستاذ عنده حساب مستخدم يحتوي على بياناته الشخصية

public class Instructor {

    private final long id;
    private final User user;
    private final String specialization;

    public Instructor(long id, User user, String specialization) {
        if (id <= 0 || user == null || (specialization != null
                && specialization.codePointCount(0, specialization.length()) > 120)) {
            throw new IllegalArgumentException("Invalid instructor data");
        }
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
