package server.entity;

// add-by-diaf | 2026-12-19
// حساب الدخول المشترك بين الطالب والأستاذ

public class User {

    private long id;
    private String firstName;
    private String lastName;
    private String email;
    private String passwordHash;

    public User(long id, String firstName, String lastName,
                String email, String passwordHash) {

        this.id = id;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.passwordHash = passwordHash;
    }

    public long getId() {
        return id;
    }

    public String getFirstName() {
        return firstName;
    }

    public String getLastName() {
        return lastName;
    }

    public String getEmail() {
        return email;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    // إرجاع الاسم الكامل لأغراض العرض
    public String getFullName() {
        return firstName + " " + lastName;
    }
}