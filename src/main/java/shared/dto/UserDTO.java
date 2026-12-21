package shared.dto;

import java.io.Serial;
import java.io.Serializable;

// add-by-diaf | 2026-12-19
// نقل بيانات المستخدم بين السيرفر والكلاينت
// بدون إرسال passwordHash

public record UserDTO(
        long id,
        String firstName,
        String lastName,
        String email
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    public String fullName() {
        return firstName + " " + lastName;
    }
}