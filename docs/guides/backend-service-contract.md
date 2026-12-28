# عقد خدمات الخلفية (Backend Service Contract) — `training-system` (T13)

## 1. القرارات المعمارية المجمّدة

| القرار | المعتمد حالياً | ملاحظة الربط |
| :--- | :--- | :--- |
| التسمية الأساسية | `Student` / `studentId` في الكود الحالي | تم الإبقاء على `TraineeAlreadyEnrolledException` كاسم تاريخي مع كود خطأ `STUDENT_ALREADY_ENROLLED`. |
| نموذج الكورس | `TrainingCourse` / `courseId` هو الأساسي في طبقة Java | المفتاح الأساسي في `training_courses` اسمه **`id`**، ويُشار إليه كـ **`course_id`** في الجداول المرتبطة (`enrolled_trainees`, `waitlist_entries`, `course_prerequisites`). |
| الصلاحيات والأدوار (`admins`) | جدول `admins(user_id PK/FK, granted_at)` مستقل عن `students` و `instructors` | يمكن للحساب الواحد أن يجمع أكثر من صفة (`studentId`, `instructorId`, `isAdmin`). |
| انتهاء الجلسة | `SessionManager` يفرض `maxLifetime` (ساعتان) و `idleTimeout` (30 دقيقة) | الجلسة الملغاة أو المنتهية تُرفض بـ `UNAUTHORIZED_ACTION`. |
| النقل عبر TCP | إضافة `Serializable` (`serialVersionUID = 1L`) إلى الـ DTOs الأربعة | متوافق مع Java Object Streams (وقرار JSON/Object Streams النهائي يُحسم مع فريق الشبكة). |
| ترتيب التزامن | **قفل الكورس ← فتح المعاملة ← `SELECT ... FOR UPDATE` ← فحص الوقت والصلاحية ← الحفظ ← `commit` ← تحديث الذاكرة ← تحرير القفل** | يمنع تداخل أي طلب ثانٍ لنفس الكورس بين `commit` وتحديث `AtomicInteger` / `ConcurrentLinkedQueue`. |

---

## 2. مصفوفة الاستثناءات وأكواد أخطاء البروتوكول (`Action`)

| الاستثناء | `ERROR_CODE` الثابت | متى يُرمى؟ |
| :--- | :--- | :--- |
| `UnauthorizedActionException` | `UNAUTHORIZED_ACTION` | جلسة مفقودة/منتهية أو صفة غير مخوّلة أو فشل إعادة التحقق من `admins`. |
| `ResourceNotFoundException` | `RESOURCE_NOT_FOUND` | الكورس أو الطالب أو المستخدم أو التسجيل غير موجود. |
| `RegistrationClosedException` | `REGISTRATION_CLOSED` | وقت الطلب (بعد اكتساب قفل صف الكورس في MySQL) خارج نافذة `[registrationStart, registrationEnd)`. |
| `PrerequisiteMissingException` | `PREREQUISITE_MISSING` | وجود متطلب سابق غير مكتمل (`COMPLETED`) — يحمل `getMissingCourseIds()`. |
| `TraineeAlreadyEnrolledException` | `STUDENT_ALREADY_ENROLLED` | الطالب لديه سجل بحالة `ENROLLED` أو `COMPLETED` في نفس الكورس (يُسمح بإعادة التسجيل بعد `CANCELLED`). |
| `CourseCapacityFullException` | `COURSE_CAPACITY_FULL` | امتلاء السعة عند استدعاء `enrollOrThrowWhenFull`. |
| `InvalidCourseException` | `INVALID_COURSE` | دورة في المتطلبات أو خفض السعة دون عدد الطلبة النشطين أو دقة زمنية لا يدعمها الحقل. |
| `DataAccessException` | `DATABASE_ERROR` | خطأ JDBC. يظل السبب على السيرفر، وتُراجع حالة قاعدة البيانات قبل إعادة طلب تعذّر تأكيد حفظه. |

## 3. عقود التكامل المطلوبة من طبقة الـ DAO (JDBC / MySQL)

### فصل JDBC عن استعلامات المشروع

| الكلاس | المسؤولية |
|---|---|
| `server.database.DatabaseConnection` | قراءة إعدادات MySQL وفتح اتصال جديد عند طلب `open()` |
| `server.database.JdbcTransactionRunner` | تنفيذ `EnrollmentService.TransactionRunner` وإدارة اتصال واحد بمستوى `READ_COMMITTED` حتى الحفظ أو التراجع ثم الإغلاق |
| `server.database.JdbcHelper` | تجهيز `PreparedStatement` وربط القيم وتحويل النتائج وإغلاق موارد الاستعلام |
| `server.dao.UserDAO` و`CourseDAO` و`EnrollmentDAO` | كتابة SQL الخاص بالجداول وتحويل الصفوف إلى كائنات المشروع |

تستخدم القراءة المستقلة `JdbcHelper.read(db, ...)` اتصالاً خاصاً بها. عندما تستقبل دالة في DAO سياق المعاملة `tx` تمرّره إلى `query` أو `update` أو `insert`. هكذا يقرأ `CourseDAO` التسجيل الذي أضافه `EnrollmentDAO` في المعاملة نفسها قبل الحفظ، وتراه الاتصالات المستقلة بعد نجاح `commit`.

### جدول `admins` (تحديث قاعدة البيانات الحالية `training_system_simple`)
```sql
USE training_system_simple;

CREATE TABLE IF NOT EXISTS admins (
    user_id BIGINT NOT NULL PRIMARY KEY,
    granted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_admins_user FOREIGN KEY (user_id) REFERENCES users(id)
) ENGINE=InnoDB;
```

### استعلام `UserDAO.findByEmail`
```sql
SELECT u.id, u.first_name, u.last_name, u.email, u.password_hash,
       s.id AS student_id, i.id AS instructor_id,
       (a.user_id IS NOT NULL) AS is_admin
FROM users u
LEFT JOIN students s ON s.user_id = u.id
LEFT JOIN instructors i ON i.user_id = u.id
LEFT JOIN admins a ON a.user_id = u.id
WHERE u.email = ?;
```
تُقرأ `student_id` و `instructor_id` باستخدام `rs.getObject(..., Long.class)` للحفاظ على `NULL` مختلفة عن الصفر.

### دوال `EnrollmentService.EnrollmentRepository` (ضمن نفس `Connection` المستخرج عبر `tx.unwrap(Connection.class)`)

| الدالة | الاستعلام / القفل المتوقع في MySQL |
| :--- | :--- |
| `findCourseForUpdate(tx, courseId)` | `SELECT ... FROM training_courses WHERE id = ? FOR UPDATE` |
| `isAdminForUpdate(tx, actorUserId)` | `SELECT user_id FROM admins WHERE user_id = ? FOR SHARE` |
| `findStudentFullName(tx, studentId)` | `SELECT CONCAT(u.first_name, ' ', u.last_name) FROM students s JOIN users u ON u.id = s.user_id WHERE s.id = ?` |
| `findPrerequisiteCourseIds(tx, courseId)` | `SELECT prerequisite_course_id FROM course_prerequisites WHERE course_id = ?` |
| `findCompletedCourseIds(tx, studentId)` | `SELECT course_id FROM enrolled_trainees WHERE student_id = ? AND status = 'COMPLETED'` |
| `findEnrollmentForUpdate(tx, courseId, studentId)` | `SELECT ... FROM enrolled_trainees WHERE course_id = ? AND student_id = ? FOR UPDATE` |
| `countEnrolledStudents(tx, courseId)` | `SELECT COUNT(*) FROM enrolled_trainees WHERE course_id = ? AND status = 'ENROLLED'` |
| `insertEnrollment` / `updateEnrollmentStatus` | إدراج `ENROLLED` أو تحديث نفس الصف (`CANCELLED` -> `ENROLLED`) عند إعادة التسجيل. |
| `findWaitlistEntriesOrderedForUpdate(tx, courseId)` | `SELECT ... FROM waitlist_entries WHERE course_id = ? ORDER BY id ASC FOR UPDATE` |
| `enqueueWaitlist` / `deleteWaitlistEntry` | إدارة صفوف `waitlist_entries` داخل نفس المعاملة. |

### دوال `CourseService.CourseRepository`
- إضافة `boolean isAdmin(long userId)` لإعادة التحقق الحي من جدول `admins` في `listCourseRoster` لغير الأستاذ المالك للكورس.

---

## 4. عقود التكامل المطلوبة من طبقة الشبكة (`ClientHandler` / `Action`)

- صلاحية العرض في الواجهة (Swing) تختلف عن تحقق السيرفر؛ السيرفر يعيد التحقق لكل طلب حساس ولا يثق بأي `studentId` أو `isAdmin` يرسله الكلاينت.
- لا يُرسل كائن `SessionContext` الداخلي عبر الشبكة.
- في `cancelEnrollmentByAdmin`: يُمرّر `session.userId()` كمنفّذ و `targetStudentId` كطالب مستهدف فقط، ويُرفض الطلب بـ `UNAUTHORIZED_ACTION` إذا سُحبت الإدارة من جدول `admins`.
- عند إغلاق اتصال TCP في `ClientHandler.finally`، يجب استدعاء `authService.logout(sessionId)`.
- حساب تشغيل السيرفر على MySQL يأخذ صلاحية `SELECT` فقط على جدول `admins` (بدون `INSERT` / `UPDATE` / `DELETE`).
