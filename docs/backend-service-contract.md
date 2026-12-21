# عقد خدمات الخلفية (Backend Service Contract) — `training-system` (T13)

## 1. القرارات المعمارية المجمّدة

| القرار | المعتمد حالياً | ملاحظة الربط المستقبلي |
| :--- | :--- | :--- |
| التسمية الأساسية | `Student` / `studentId` في الكود الحالي | تم الإبقاء على `TraineeAlreadyEnrolledException` كاسم تاريخي مع كود خطأ `STUDENT_ALREADY_ENROLLED`. |
| نموذج الكورس | `TrainingCourse` / `courseId` هو الأساسي في طبقة Java | يرتبط مباشرة بجدول `training_courses` (`course_id`) بدون دفعات (`course_offerings`). |
| النقل عبر TCP | إضافة `Serializable` (`serialVersionUID = 1L`) إلى الـ DTOs الأربعة | متوافق مع Java Object Streams (`ObjectInputStream` / `ObjectOutputStream`). |
| الصلاحيات والأدوار | `SessionContext.Role` (`STUDENT`, `INSTRUCTOR`, `ADMIN`) | دون تعديل بنية `User` / `UserDTO` الأساسية. |

---

## 2. مصفوفة الاستثناءات وأكواد أخطاء البروتوكول (`Action`)

| الاستثناء | `ERROR_CODE` الثابت | متى يُرمى؟ |
| :--- | :--- | :--- |
| `UnauthorizedActionException` | `UNAUTHORIZED_ACTION` | جلسة مفقودة/منتهية أو دور غير مصرح له (مثل طلب تسجيل بدون دور `STUDENT`). |
| `ResourceNotFoundException` | `RESOURCE_NOT_FOUND` | الكورس أو الطالب أو المستخدم أو التسجيل غير موجود. |
| `RegistrationClosedException` | `REGISTRATION_CLOSED` | وقت الطلب خارج نافذة `[registrationStart, registrationEnd)`. |
| `PrerequisiteMissingException` | `PREREQUISITE_MISSING` | وجود متطلب سابق غير مكتمل (`COMPLETED`) — يحمل `getMissingCourseIds()`. |
| `TraineeAlreadyEnrolledException` | `STUDENT_ALREADY_ENROLLED` | الطالب لديه سجل بحالة `ENROLLED` أو `COMPLETED` في نفس الكورس (يُسمح بإعادة التسجيل بعد `CANCELLED`). |
| `CourseCapacityFullException` | `COURSE_CAPACITY_FULL` | امتلاء السعة عند استدعاء `enrollOrThrowWhenFull`. |

---

## 3. عقود التكامل المطلوبة من طبقة الـ DAO (JDBC / MySQL)

يجب أن تستخدم جميع عمليات `EnrollmentService` كائن `TransactionRunner` يضبط:

```java
conn.setAutoCommit(false);
// تنفيذ callback
conn.commit();
// في حالة أي استثناء:
conn.rollback();
```

الدوال المطلوبة ضمن `EnrollmentService.EnrollmentRepository` (باستخدام نفس الـ `Connection` المستخرج عبر `tx.unwrap(Connection.class)`):

| الدالة | الاستعلام/القفل المتوقع في MySQL |
| :--- | :--- |
| `findCourseForUpdate(tx, courseId)` | `SELECT ... FROM training_courses WHERE id = ? FOR UPDATE` |
| `findStudentFullName(tx, studentId)` | `SELECT CONCAT(u.first_name, ' ', u.last_name) FROM students s JOIN users u ON u.id = s.user_id WHERE s.id = ?` |
| `findPrerequisiteCourseIds(tx, courseId)` | `SELECT prerequisite_course_id FROM course_prerequisites WHERE course_id = ?` |
| `findCompletedCourseIds(tx, studentId)` | `SELECT course_id FROM enrolled_trainees WHERE student_id = ? AND status = 'COMPLETED'` |
| `findEnrollmentForUpdate(tx, courseId, studentId)` | `SELECT ... FROM enrolled_trainees WHERE course_id = ? AND student_id = ? FOR UPDATE` |
| `countEnrolledStudents(tx, courseId)` | `SELECT COUNT(*) FROM enrolled_trainees WHERE course_id = ? AND status = 'ENROLLED'` |
| `insertEnrollment` / `updateEnrollmentStatus` | إدراج `ENROLLED` أو تحديث نفس الصف (`CANCELLED` -> `ENROLLED`) عند إعادة التسجيل. |
| `findWaitlistEntriesOrderedForUpdate(tx, courseId)` | `SELECT ... FROM waitlist_entries WHERE course_id = ? ORDER BY id ASC FOR UPDATE` |
| `enqueueWaitlist` / `deleteWaitlistEntry` | إدارة صفوف `waitlist_entries` داخل نفس المعاملة. |

---

## 4. عقود التكامل المطلوبة من طبقة الشبكة (`ClientHandler` / `Action`)

- يجب استخراج `SessionContext` من الاتصال الحالي على السيرفر عبر `AuthService.requireAuthenticated(sessionId)` فقط.
- **ممنوع** تمرير أو اعتماد `studentId` قادم من طلب الكلاينت في أوامر التسجيل أو الإلغاء.
- يجب ربط كل استثناء أعلاه بحقله `ERROR_CODE` في كائن `Response` الموحّد عند بنائه.
- عند إغلاق اتصال TCP في `ClientHandler.finally`، يجب استدعاء `authService.logout(sessionId)`.
