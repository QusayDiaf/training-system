package shared.dto;

// add-by-diaf | 2026-12-19
// نقل بيانات المستخدم بين السيرفر والكلاينت
// بدون إرسال passwordHash

public record UserDTO(
        long id,
        String firstName,
        String lastName,
        String email
) {

    public String fullName() {
        return firstName + " " + lastName;
    }
}