package shared.dto;

import java.io.Serial;
import java.io.Serializable;

// add-by-diaf | 2026-12-19
// نقل بيانات الطالب بين السيرفر والكلاينت
// Composition باستخدام UserDTO لبيانات الحساب

public record StudentDTO(
        long id,
        UserDTO user,
        String studentNumber
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;
}