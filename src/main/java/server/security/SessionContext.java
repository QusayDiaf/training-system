package server.security;

import java.time.Instant;
import java.util.Objects;

/**
 * سياق الجلسة الموثّقة المرتبط باتصال عميل واحد على السيرفر.
 * يحتوي على الهوية المعتمدة من السيرفر فقط (بدون الاعتماد على أي معرّف يرسله الكلاينت).
 *
 * ملاحظة نموذج الصلاحيات المعتمد:
 * - يمكن لحساب واحد أن يجمع أكثر من صفة بشكل مستقل:
 *   studentId != null -> طالب (students)
 *   instructorId != null -> أستاذ (instructors)
 *   isAdmin == true -> مشرف (admins.user_id)
 * - قيمة isAdmin هنا للعرض الأولي فقط؛ يجب إعادة التحقق من جدول admins على السيرفر
 *   عند تنفيذ أي عملية إدارية حساسة.
 */
public record SessionContext(
        String sessionId,
        long userId,
        String email,
        Long studentId,
        Long instructorId,
        boolean isAdmin,
        Instant createdAt
) {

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
        if (studentId != null && studentId <= 0) {
            throw new IllegalArgumentException("studentId يجب أن يكون رقماً موجباً.");
        }
        if (instructorId != null && instructorId <= 0) {
            throw new IllegalArgumentException("instructorId يجب أن يكون رقماً موجباً.");
        }
        Objects.requireNonNull(createdAt, "createdAt مطلوب.");
    }

    public boolean isStudent() {
        return studentId != null;
    }

    public boolean isInstructor() {
        return instructorId != null;
    }

    public long requireStudentId() {
        if (studentId == null) {
            throw new IllegalStateException("المستخدم الحالي لا يملك ملف طالب.");
        }
        return studentId;
    }

    public long requireInstructorId() {
        if (instructorId == null) {
            throw new IllegalStateException("المستخدم الحالي لا يملك ملف أستاذ.");
        }
        return instructorId;
    }
}
