package server.entity;

// add-by-diaf | 2026-12-19

public class User {

    private final long id;
    private final String firstName;
    private final String lastName;
    private final String email;
    private final String passwordHash;

    public User(long id, String firstName, String lastName,
                String email, String passwordHash) {

        if (id <= 0 || !valid(firstName, 150) || !valid(lastName, 150)
                || !valid(email, 254) || !valid(passwordHash, 255)) {
            throw new IllegalArgumentException("Invalid user data");
        }
        this.id = id;
        this.firstName = firstName;
        this.lastName = lastName;
        this.email = email;
        this.passwordHash = passwordHash;
    }

    private static boolean valid(String value, int limit) {
        return value != null && !value.isBlank() && value.codePointCount(0, value.length()) <= limit;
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
