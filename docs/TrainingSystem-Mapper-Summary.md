# TrainingSystem | ملخص الفريق بعد إكمال الـ Mappers

**19 ديسمبر 2026 · Java 21 · نظام التسجيل في الدورات وورش العمل**

كتبنا **7 Entities و4 DTOs و4 Mappers**. نقدروا توا نحوّلوا بيانات السيرفر إلى بيانات جاهزة للعرض. الخطوة الجاية هي تحديد شكل الطلب والرد داخل `shared/protocol`، ونبدأوا بـ `Action.java`.

## 1. شنو أنجزنا؟

| الجزء | النتيجة |
|---|---|
| MySQL | تصميم سبعة جداول وسكربت إنشاء وتحديث حسابات المستخدمين |
| server/entity | User وStudent وInstructor وTrainingCourse وTechnicalWorkshop وCertificationCourse وEnrollment |
| shared/dto | UserDTO وStudentDTO وCourseDTO وEnrollmentDTO باستخدام Java records |
| server/mapper | أربع ميثودات static باسم toDTO، كل واحدة في كلاس مستقل |
| التشغيل | ربط قاعدة البيانات والشبكة والواجهات ما زال ضمن المراحل الجاية |

**عند دمج الشغل** · أرشيف Step06 القديم فيه ملفات DTO وMapper فاضية. اللي يبدأ منه يحتاج يضيف الأكواد الثمانية اللي كتبناها بعده. اعتمدنا Student.java وStudentDTO.java وStudentMapper.java. لازم اسم الملف يطابق اسم الـ public class أو record بالحروف نفسها.

## 2. القرارات الأساسية

- **الحسابات** · جدول users فيه first_name وlast_name وemail فريد وpassword_hash مع id. الدخول المخطط بالإيميل وكلمة المرور. getFullName() تجمع الاسم واللقب للعرض. نستخدم TrainingSystem-Fresh.sql لقاعدة جديدة أو TrainingSystem-Update-Users-Fixed.sql لتحديث الحسابات في النسخة المبسطة القديمة بعد النسخ الاحتياطي.
- **الطالب والأستاذ** · طبقنا تركيب الكائنات. كل Student وInstructor عنده مرجع إلى User. رقم الحساب مستقل عن رقم ملف الطالب ورقم ملف الأستاذ.
- **الكورسات** · TrainingCourse أب مجرّد. TechnicalWorkshop وCertificationCourse يرثوا منه ويحددوا النوع عبر getCourseType(). السعة والمواعيد والأستاذ واعتماد الشهادة في training_courses مباشرة، بدون دفعات.
- **التسجيل** · المفتاح المركب في enrolled_trainees هو course_id مع student_id. الحالات ENROLLED وCOMPLETED وCANCELLED. الدرجة اختيارية من 0 إلى 100. عند إعادة التسجيل بعد الإلغاء نحدّث نفس الصف.
- **الشروط والانتظار** · المتطلبات في course_prerequisites، ونعتمد COMPLETED لإثبات الإكمال. الانتظار في waitlist_entries بترتيب id تصاعدياً. الإلغاء والترقية ما زالوا يحتاجوا تنفيذ داخل الخدمة.

## 3. كيف تخدم الـ Mappers الأربعة؟

الـ Entity تمثل بيانات السيرفر. الخدمة تجهّز القيم المطلوبة للعملية، والـ Mapper يحوّلها إلى DTO تستعملها الواجهة. إرسالها عبر TCP مسؤولية طبقة الشبكة لاحقاً.

| الكلاس | مدخلات toDTO بالترتيب | النتيجة |
|---|---|---|
| UserMapper | User user | ينسخ id وfirstName وlastName وemail، ويستبعد passwordHash |
| StudentMapper | Student student | ينسخ رقم ملف الطالب ورقمه الدراسي ويستعمل UserMapper لتحويل الحساب الداخلي |
| CourseMapper | TrainingCourse course، String instructorName، int availableSeats، LocalDateTime now | يخدم النوعين، ينقل اسم الأستاذ والمتاح ويستدعي isRegistrationOpen(now) |
| EnrollmentMapper | Enrollment enrollment، String courseTitle، String studentName | يضيف العنوان والاسم، ويحوّل الحالة إلى String باستخدام name() ويحافظ على الدرجة |

### كيف يستفيد StudentMapper من UserMapper؟

```mermaid
flowchart TD
    A["Student"] --> B["StudentMapper"]
    B -->|"student.getUser()"| C["UserMapper"]
    C --> D["UserDTO"]
    B -->|"id + studentNumber"| E["StudentDTO"]
    D -->|"user"| E
```

لو الحساب رقمه 15 وملف الطالب رقمه 7، فإن `studentDTO.user().id()` ترجع 15 و`studentDTO.id()` ترجع 7. نستخدم 7 عند ربط التسجيل بالطالب في قاعدة البيانات. السيرفر يحدد صاحب الطلب من حساب الجلسة.

## 4. مثال عملي على التسجيل

سالم علي رقمه 7 وتسجّل في كورس Java رقمه 21. هذا مثال داخل ميثود بعد استيراد الكلاسات.

```java
Enrollment enrollment = new Enrollment(
    21, 7, Enrollment.Status.ENROLLED,
    LocalDateTime.of(2026, 12, 19, 9, 0), null
);

EnrollmentDTO dto = EnrollmentMapper.toDTO(
    enrollment, "Java", "سالم علي"
);

System.out.println(dto.studentName());
System.out.println(dto.courseTitle());
System.out.println(dto.status());
System.out.println(dto.finalScore() == null ? "لم تُرصد" : dto.finalScore());
```

| الطالب | الكورس | الحالة | الدرجة |
|---|---|---|---|
| سالم علي | Java | ENROLLED | لم تُرصد |

نستعمل `enrollment.getStatus().name()` لأن الحالة Enum داخل السيرفر والـ DTO يستقبل String. هكي تبقى shared مستقلة عن server.entity.

وفي عرض الكورسات، ممكن تكون `registrationOpen = true` و`availableSeats = 0` مع بعض. الوقت ما زال مفتوح والكورس ممتلئ. عند الضغط على تسجيل تعاود الخدمة التحقق من الوقت والمقاعد قبل الحفظ.

## 5. شنو اختبرنا؟

أعدنا بناء أكواد DTO وMapper من المحادثة وجرّبناها على Java 21 مع Entities نسخة Step06. الاختبار في الذاكرة وما يشملش النسخة المحلية على جهاز كل عضو.

- [x] UserMapper وStudentMapper رجعوا القيم المتوقعة مع اختلاف رقم الطالب عن رقم الحساب وغياب passwordHash عن UserDTO.
- [x] CourseMapper رجّع النوع الصحيح للورشة ودورة الشهادة. جرّبنا لحظة فتح التسجيل ولحظة إغلاقه وكورساً ممتلئاً.
- [x] EnrollmentMapper حافظ على حالات التسجيل الثلاث والفرق بين null وصفر و87.25.
- [ ] التأكد من تشغيل MySQL على جهاز الفريق وربط البيانات الفعلية.
- [ ] تجربة إرسال الطلب والرد عبر TCP وتشغيل عميلين بالتزامن.

## 6. ترتيب الشغل الجاي

| الترتيب | الجزء | علامة الإنجاز |
|---|---|---|
| 1 | shared/protocol | تعريف Action ثم Request ثم Response وتجربة رد نجاح ورد خطأ |
| 2 | server/exception | معالجة امتلاء الكورس ونقص المتطلبات وتكرار التسجيل بالاستثناءات الثلاثة |
| 3 | server/dao | ربط MySQL باستخدام JDBC وPreparedStatement واختبار القراءة والحفظ والتراجع |
| 4 | server/service | دخول بالإيميل وجلب الكورسات وتحويل النتائج باستخدام الـ Mappers |
| 5 | network وواجهات Swing الأولى | سيرفر وعميلان وعرض الكورسات مع Logging إلى ملف |
| 6 | التسجيل والانتظار | قفل لكل كورس وAtomicInteger للمقاعد وConcurrentLinkedQueue للانتظار، مع إلغاء وترقية في معاملة واحدة |
| 7 | الاختبار والتسليم | تجربة آخر مقعد وإثبات الترقية، ثم ZIP وSQL وWorksheet وفيديو العرض |

**أول جلسة جاية** · نبدأ بـ `shared/protocol/Action.java` ونحدد العمليات اللي يحتاجها الكلاينت. نراجع مثال GET_COURSES ونفرّق بين اسم العملية، والطلب اللي يبعثه العميل، والرد اللي يحمل قائمة CourseDTO. شكل الرسالة وطريقة نقلها عبر TCP ما زالوا للنقاش.
