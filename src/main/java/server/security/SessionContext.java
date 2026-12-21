package server.security;

import java.time.Instant;
import java.util.Objects;

/**
 * سياق الجلسة الموثّقة المرتبط باتصال عميل واحد على السيرفر.
 * يحتوي على الهوية المعتمدة من السيرفر فقط (بدون الاعتماد على studentId القادم من الكلاينت).
 *
 * ملاحظة: تمت إضافة enum Role هنا دون تعديل بنية User / UserDTO الأساسية.
 */
public record SessionContext(
        String sessionId,
        long userId,
        String email,
        Role role,
        Long studentId,
        Long instructorId,
        Instant createdAt
) {

    public enum Role {
        STUDENT,
        INSTRUCTOR,
        ADMIN
    }

    public SessionContext {
        if (sessionId == null || sessionId.isBlank()) {
            throw new IllegalArgumentException("sessionId مطلوب.");
        }
        if (userId <= 0) {
            throw new IllegalArgumentException("userId يجب أن يكون رقماً موجباً.");
        }
        if (email == null || email.isBlank()) {
            throw new IllegalArgumentException("email مطلوب.");
        }
        Objects.requireNonNull(role, "role مطلوب.");
        Objects.requireNonNull(createdAt, "createdAt مطلوب.");

        if (role == Role.STUDENT && (studentId == null || studentId <= 0)) {
            throw new IllegalArgumentException("جلسة STUDENT تتطلب studentId صالحاً.");
        }
        if (role == Role.INSTRUCTOR && (instructorId == null || instructorId <= 0)) {
            throw new IllegalArgumentException("جلسة INSTRUCTOR تتطلب instructorId صالحاً.");
        }
    }

    public boolean isStudent() {
        return role == Role.STUDENT;
    }

    public boolean isInstructor() {
        return role == Role.INSTRUCTOR;
    }

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public long requireStudentId() {
        if (role != Role.STUDENT || studentId == null) {
            throw new IllegalStateException("المستخدم الحالي لا يملك صلاحية طالب.");
        }
        return studentId;
    }

    public long requireInstructorId() {
        if (role != Role.INSTRUCTOR || instructorId == null) {
            throw new IllegalStateException("المستخدم الحالي لا يملك صلاحية مدرّب.");
        }
        return instructorId;
    }
}
