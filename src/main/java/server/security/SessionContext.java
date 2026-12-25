package server.security;

import server.exception.UnauthorizedActionException;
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
public final class SessionContext {
    private final SessionManager issuer;
    private final String sessionId;
    private final long userId;
    private final String email;
    private final Long studentId;
    private final Long instructorId;
    private final boolean isAdmin;
    private final Instant createdAt;

    SessionContext(SessionManager issuer, String sessionId, long userId, String email,
                   Long studentId, Long instructorId, boolean isAdmin, Instant createdAt) {
        this.issuer = Objects.requireNonNull(issuer);
        this.sessionId = sessionId;
        this.userId = userId;
        this.email = email;
        this.studentId = studentId;
        this.instructorId = instructorId;
        this.isAdmin = isAdmin;
        this.createdAt = createdAt;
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

    public String sessionId() { return sessionId; }
    public long userId() { return userId; }
    public String email() { return email; }
    public Long studentId() { return studentId; }
    public Long instructorId() { return instructorId; }
    public boolean isAdmin() { return isAdmin; }
    public Instant createdAt() { return createdAt; }

    public static void requireActive(SessionContext session) {
        if (session == null || session.issuer.requireSession(session.sessionId) != session) {
            throw new UnauthorizedActionException("الجلسة غير صالحة.");
        }
    }

    public boolean isStudent() {
        return studentId != null;
    }

    public boolean isInstructor() {
        return instructorId != null;
    }

    public long requireStudentId() {
        if (studentId == null) {
            throw new UnauthorizedActionException("المستخدم الحالي لا يملك ملف طالب.");
        }
        return studentId;
    }

    public long requireInstructorId() {
        if (instructorId == null) {
            throw new UnauthorizedActionException("المستخدم الحالي لا يملك ملف أستاذ.");
        }
        return instructorId;
    }
}
