package shared.dto;

// add-by-diaf | 2026-12-19
// نقل بيانات الطالب بين السيرفر والكلاينت
// Composition باستخدام UserDTO لبيانات الحساب

public record StudentDTO(
        long id,
        UserDTO user,
        String studentNumber
) {}