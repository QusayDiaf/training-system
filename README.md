<div dir="rtl">

# نظام التسجيل في الدورات وورش العمل

**Workshop & Training Course Enrollment System — T13**

نظام Client-Server مكتوب بلغة Java لإدارة الدورات والورش. يسجّل الطلاب من واجهة Swing تتصل بخادم TCP، ويحفظ الخادم البيانات في MySQL. يمنع النظام تعارض الحجز على المقعد الأخير، ويدير قائمة الانتظار والترقية منها تلقائيًا.

## المحتويات

1. [المزايا](#المزايا)
2. [التقنيات](#التقنيات)
3. [بنية المشروع](#بنية-المشروع)
4. [التشغيل خطوة بخطوة](#التشغيل-خطوة-بخطوة)
5. [تجربة النظام](#تجربة-النظام)
6. [قواعد الأعمال](#قواعد-الأعمال)
7. [التزامن](#التزامن)
8. [البروتوكول والأخطاء](#البروتوكول-والأخطاء)
9. [قاعدة البيانات](#قاعدة-البيانات)
10. [سجل العمليات](#سجل-العمليات)
11. [الاختبارات](#الاختبارات)
12. [مطابقة متطلبات المشروع](#مطابقة-متطلبات-المشروع)
13. [القيود الحالية](#القيود-الحالية)
14. [حل المشكلات](#حل-المشكلات)
15. [الوثائق](#الوثائق)
16. [فريق العمل](#فريق-العمل)

## المزايا

| المستخدم | ما يمكنه فعله |
|---|---|
| الطالب | عرض الدورات وتفاصيلها، التسجيل، دخول قائمة الانتظار ومعرفة ترتيبه، إلغاء التسجيل، عرض حالته ودرجاته |
| المدرّب | عرض دوراته وطلابها، رصد الدرجات، اعتماد إكمال الدورة |
| المشرف | إنشاء الدورات وتعديلها، عرض المسجلين، إلغاء تسجيل طالب، عرض المستخدمين المرتبطين بالدورات |

يمكن للحساب الواحد أن يجمع أكثر من صفة، ويختار المستخدم الصفة عند الدخول.

## التقنيات

| الجزء | التقنية |
|---|---|
| اللغة | Java 21 |
| البناء | Maven |
| قاعدة البيانات | MySQL 8 عبر JDBC (Connector/J 9.7.0) |
| الشبكة | TCP Sockets مع Object Streams |
| الواجهة | Swing |
| كلمات المرور | BCrypt |
| السجل | Java Logging |
| الاختبارات | JUnit 6 |

## بنية المشروع

</div>

```text
training-system/
├── database/schema.sql        DDL for the 8 tables
├── docs/
│   ├── guides/                Service contract and team guides
│   ├── reports/               Implementation and review reports
│   └── uml/                   Class diagram (draw.io)
├── src/main/java/
│   ├── client/
│   │   ├── controller/        AppController, TrainingGateway, MockGateway
│   │   ├── network/           NetworkClientMain, ServerConnection
│   │   ├── view/              Swing screens
│   │   └── ClientMain.java    UI preview with in-memory data (no server)
│   ├── server/
│   │   ├── concurrency/       Per-course locks and waitlist state
│   │   ├── dao/               SQL for users, courses and enrollments
│   │   ├── database/          Connections, transactions, JDBC helper
│   │   ├── entity/            Domain classes
│   │   ├── exception/         Custom exceptions
│   │   ├── mapper/            Entity -> DTO
│   │   ├── network/           Server, ClientHandler, RequestHandler
│   │   ├── security/          Sessions
│   │   ├── service/           Business rules
│   │   └── ServerMain.java    Console demo of the services (no TCP)
│   └── shared/
│       ├── dto/               Data sent between client and server
│       └── protocol/          Action, Request, Response, Wire
└── src/test/java/             Unit and MySQL integration tests
```

<div dir="rtl">

مسار الطلب:

</div>

```mermaid
flowchart LR
    A[Swing Views] --> B[AppController]
    B --> C[ServerConnection]
    C <-->|TCP 5000| D[ClientHandler]
    D --> E[RequestHandler]
    E --> F[Services]
    F --> G[DAO / JDBC]
    G --> H[(MySQL)]
```

<div dir="rtl">

### نقاط التشغيل

| الكلاس | الغرض |
|---|---|
| `server.network.Server` | **الخادم الفعلي** |
| `client.network.NetworkClientMain` | **العميل الفعلي** المتصل بالخادم |
| `client.ClientMain` | معاينة الواجهات ببيانات في الذاكرة، دون خادم أو قاعدة بيانات |
| `server.ServerMain` | عرض قواعد الأعمال من الـ Console، دون شبكة |

## التشغيل خطوة بخطوة

### 1. المتطلبات

- JDK 21 أو أحدث
- Maven 3.9 أو أحدث، أو بيئة تتضمنه مثل IntelliJ IDEA أو NetBeans
- MySQL Server 8.0 (جُرّب المشروع على 8.0.46)

> **تنبيه:** قاعدة XAMPP هي MariaDB وليست MySQL. جُرّب الإصدار 10.4 ولا يعمل مع المشروع، لأنه لا يدعم الترتيب `utf8mb4_0900_ai_ci` ولا صيغة الأقفال المستخدمة.

### 2. إنشاء قاعدة البيانات

من MySQL Workbench أو DBeaver أنشئ قاعدة جديدة:

</div>

```sql
CREATE DATABASE training_system CHARACTER SET utf8mb4;
USE training_system;
```

<div dir="rtl">

ثم شغّل محتوى الملف [`database/schema.sql`](database/schema.sql) كاملًا على هذه القاعدة. الملف مخصص لقاعدة فارغة.

### 3. إضافة بيانات تجريبية

لا توجد شاشة لإنشاء الحسابات، لذلك تُضاف الحسابات الأولى من SQL. شغّل النص التالي **مرة واحدة** على القاعدة الجديدة:

</div>

<!-- seed:start -->
```sql
USE training_system;

-- Local demo accounts only. The password of every account is: Training@2026
SET @hash = '$2a$10$cwr3zOhH4UceO9VQvA9r7.8WE9XDrUfp6dhOHSS1Etapi9rUcAba6';

INSERT INTO users (id, first_name, last_name, email, password_hash) VALUES
  (1, 'Huda',   'Yousef', 'admin@training.test',   @hash),
  (2, 'Ahmed',  'Ali',    'trainer@training.test', @hash),
  (3, 'Salem',  'Omar',   'salem@training.test',   @hash),
  (4, 'Maryam', 'Khaled', 'maryam@training.test',  @hash),
  (5, 'Ali',    'Hasan',  'ali@training.test',     @hash);

INSERT INTO admins (user_id) VALUES (1);
INSERT INTO instructors (id, user_id, specialization) VALUES (1, 2, 'Java');
INSERT INTO students (id, user_id, student_number) VALUES (1, 3, 'S001'), (2, 4, 'S002'), (3, 5, 'S003');

INSERT INTO training_courses
  (id, title, course_type, instructor_id, capacity, registration_start, registration_end, start_date, end_date, is_certificate_accredited)
VALUES
  (1, 'Java Basics',   'TECHNICAL_WORKSHOP',   1, 20, NOW() - INTERVAL 1 DAY, NOW() + INTERVAL 30 DAY, NOW() + INTERVAL 31 DAY, NOW() + INTERVAL 40 DAY, 0),
  (2, 'Advanced Java', 'CERTIFICATION_COURSE', 1, 15, NOW() - INTERVAL 1 DAY, NOW() + INTERVAL 45 DAY, NOW() + INTERVAL 46 DAY, NOW() + INTERVAL 60 DAY, 1),
  (3, 'JDBC Workshop', 'TECHNICAL_WORKSHOP',   1,  1, NOW() - INTERVAL 1 DAY, NOW() + INTERVAL 30 DAY, NOW() + INTERVAL 31 DAY, NOW() + INTERVAL 33 DAY, 0),
  (4, 'SQL Basics',    'TECHNICAL_WORKSHOP',   1, 25, NOW() - INTERVAL 9 DAY, NOW() - INTERVAL 1 DAY,  NOW() + INTERVAL 1 DAY,  NOW() + INTERVAL 5 DAY,  0);

-- Advanced Java requires Java Basics.
INSERT INTO course_prerequisites (course_id, prerequisite_course_id) VALUES (2, 1);
```
<!-- seed:end -->

<div dir="rtl">

| الحساب | الصفة |
|---|---|
| `admin@training.test` | مشرف |
| `trainer@training.test` | مدرّب |
| `salem@training.test` و`maryam@training.test` و`ali@training.test` | طلاب |

كلمة المرور لكل الحسابات `Training@2026`. هذه الحسابات للتجربة المحلية فقط.

### 4. البناء

من جذر المشروع:

</div>

```sh
mvn package dependency:copy-dependencies
```

<div dir="rtl">

ينتج الملف `target/training-system-1.0-SNAPSHOT.jar`، وتوضع المكتبات في `target/dependency`.

### 5. تشغيل الخادم

يقرأ الخادم إعدادات قاعدة البيانات من متغيرات البيئة:

| المتغير | مثال |
|---|---|
| `TRAINING_DB_URL` | `jdbc:mysql://127.0.0.1:3306/training_system` |
| `TRAINING_DB_USER` | `root` |
| `TRAINING_DB_PASSWORD` | كلمة مرور MySQL على جهازك |

**Windows (PowerShell):**

</div>

```powershell
$env:TRAINING_DB_URL = "jdbc:mysql://127.0.0.1:3306/training_system"
$env:TRAINING_DB_USER = "root"
$env:TRAINING_DB_PASSWORD = "your-password"
java -cp "target/training-system-1.0-SNAPSHOT.jar;target/dependency/*" server.network.Server
```

<div dir="rtl">

**macOS / Linux:**

</div>

```sh
export TRAINING_DB_URL="jdbc:mysql://127.0.0.1:3306/training_system"
export TRAINING_DB_USER="root"
export TRAINING_DB_PASSWORD="your-password"
java -cp "target/training-system-1.0-SNAPSHOT.jar:target/dependency/*" server.network.Server
```

<div dir="rtl">

يعمل الخادم عندما تظهر رسالة `Listening on /127.0.0.1:5000`. أوقفه بالضغط على Ctrl+C.

### 6. تشغيل العميل

افتح نافذة طرفية جديدة لكل عميل. لا يحتاج العميل إلى متغيرات قاعدة البيانات.

**Windows:**

</div>

```powershell
java -cp "target/training-system-1.0-SNAPSHOT.jar;target/dependency/*" client.network.NetworkClientMain
```

<div dir="rtl">

**macOS / Linux:**

</div>

```sh
java -cp "target/training-system-1.0-SNAPSHOT.jar:target/dependency/*" client.network.NetworkClientMain
```

<div dir="rtl">

**من IntelliJ IDEA:** افتح المشروع كمشروع Maven، وشغّل `server.network.Server` بعد إضافة المتغيرات الثلاثة في **Run Configuration ← Environment variables**، ثم شغّل `client.network.NetworkClientMain`. لفتح أكثر من عميل فعّل **Allow multiple instances**.

## تجربة النظام

سيناريو مختصر يوضح منع التعارض والترقية. شغّل الخادم وعميلين:

1. ادخل بحساب Salem في العميل الأول، وبحساب Maryam في الثاني.
2. سجّل Salem في **JDBC Workshop**. فيها مقعد واحد، فيحصل عليه.
3. سجّل Maryam في الدورة نفسها، فتدخل قائمة الانتظار بالترتيب 1.
4. ألغِ تسجيل Salem من صفحة **تسجيلاتي**.
5. اضغط **تحديث** عند Maryam، فتظهر حالتها **مسجّل** بعد الترقية التلقائية.

حالات أخرى:

- التسجيل في **Advanced Java** يُرفض قبل إكمال **Java Basics**.
- التسجيل في **SQL Basics** يُرفض لأن فترته انتهت.
- يدخل المدرّب من حسابه لرصد الدرجة واعتماد الإكمال، ثم يصبح التسجيل في Advanced Java مقبولًا.

## قواعد الأعمال

- يُقبل التسجيل من لحظة فتحه حتى ما قبل لحظة إغلاقه.
- يجب إكمال المتطلبات السابقة بحالة `COMPLETED`، ولا يكفي التسجيل فيها.
- لا يمكن تكرار التسجيل في دورة مسجّلة أو مكتملة. يُسمح بإعادة التسجيل بعد الإلغاء، وتُمسح الدرجة القديمة.
- عند امتلاء الدورة يدخل الطالب قائمة الانتظار تلقائيًا حسب أسبقية الطلب.
- عند الإلغاء يُرقّى أقدم منتظر مؤهل في المعاملة نفسها.
- الدرجة من 0 إلى 100 بمنزلتين عشريتين، ويرصدها مدرّب الدورة فقط، ولا يقيّم المدرّب نفسه.
- لا تُخفّض سعة الدورة تحت عدد المسجلين، وتُرفض المتطلبات الدائرية.
- تنتهي الجلسة بعد 30 دقيقة خمول أو ساعتين كحد أقصى، وتُلغى عند انقطاع الاتصال.

## التزامن

ينفّذ كل طلب تسجيل أو إلغاء بهذا الترتيب:

1. أخذ قفل عادل خاص بالدورة (`ReentrantLock`)، فلا تعطّل دورة دورة أخرى.
2. فتح معاملة، وقفل صف الدورة في MySQL بـ `SELECT ... FOR UPDATE`.
3. فحص الجلسة والوقت والمتطلبات والسعة، ثم الحفظ.
4. تنفيذ `commit`، أو `rollback` عند أي خطأ.
5. تحديث حالة الذاكرة (`AtomicInteger` و`ConcurrentLinkedQueue`)، ثم تحرير القفل.

يخدم الخادم كل اتصال في Virtual Thread مستقل، بحد أقصى 64 اتصالًا في الوقت نفسه. وتنفّذ الواجهة طلبات الشبكة في `SwingWorker` حتى لا تتجمد.

## البروتوكول والأخطاء

كل رسالة تبدأ بطولها (4 بايت) يليه كائن `Request` أو `Response`. يحدد الخادم حجمًا أقصى للرسالة، ولا يقبل إلا الأنواع المتوقعة. تؤخذ هوية المستخدم من جلسة الاتصال، ولا يعتمد الخادم على رقم يرسله العميل.

| المجموعة | العمليات |
|---|---|
| الحساب | `LOGIN`, `LOGOUT`, `GET_CURRENT_USER` |
| الدورات | `GET_COURSES`, `GET_COURSE_BY_ID`, `GET_PREREQUISITES` |
| الطالب | `ENROLL`, `CANCEL_ENROLLMENT`, `GET_MY_ENROLLMENTS`, `GET_WAITLIST_POSITION` |
| المدرّب | `GET_ROSTER`, `GRADE`, `COMPLETE` |
| المشرف | `GET_ROSTER`, `REMOVE_STUDENT`, `SAVE_COURSE`, `GET_USERS` |

| الاستثناء | رمز الخطأ |
|---|---|
| `UnauthorizedActionException` | `UNAUTHORIZED_ACTION` |
| `ResourceNotFoundException` | `RESOURCE_NOT_FOUND` |
| `RegistrationClosedException` | `REGISTRATION_CLOSED` |
| `PrerequisiteMissingException` | `PREREQUISITE_MISSING` |
| `TraineeAlreadyEnrolledException` | `STUDENT_ALREADY_ENROLLED` |
| `CourseCapacityFullException` | `COURSE_CAPACITY_FULL` |
| `InvalidCourseException` | `INVALID_COURSE` |
| `DataAccessException` | `DATABASE_ERROR` |

يعيد الخادم أيضًا `INVALID_REQUEST` و`INVALID_STATE` و`SERVER_ERROR`. لا تُرسل تفاصيل SQL إلى العميل.

## قاعدة البيانات

| الجدول | المحتوى |
|---|---|
| `users` | الحسابات والبريد وتجزئة كلمة المرور |
| `students` | ملفات الطلاب |
| `instructors` | ملفات المدرّبين |
| `admins` | حسابات المشرفين |
| `training_courses` | الدورات والورش والسعة والمواعيد |
| `course_prerequisites` | المتطلبات السابقة |
| `enrolled_trainees` | التسجيلات والحالات والدرجات |
| `waitlist_entries` | قائمة الانتظار |

الجداول مرتبطة بمفاتيح أجنبية، وكل القيم تُمرر عبر `PreparedStatement`.

## سجل العمليات

يكتب الخادم الاتصالات والعمليات والأخطاء في مجلد المستخدم:

- **Windows:** `%USERPROFILE%\training-system-logs\server-0.log`
- **macOS / Linux:** `~/training-system-logs/server-0.log`

يُدوَّر السجل على 4 ملفات، حجم كل منها 1 ميجابايت تقريبًا. لا يحتوي على كلمات المرور.

## الاختبارات

الاختبارات المحلية لا تحتاج قاعدة بيانات:

</div>

```sh
mvn test
```

<div dir="rtl">

لتشغيل كل الاختبارات على MySQL عيّن حسابًا يستطيع إنشاء قواعد مؤقتة وحذفها:

</div>

```powershell
$env:TRAINING_TEST_DB_USER = "root"
$env:TRAINING_TEST_DB_PASSWORD = "your-password"
mvn -Pmysql-it verify
```

<div dir="rtl">

المنفذ الافتراضي 3306، ويمكن تغييره بالمتغير `TRAINING_TEST_DB_PORT`. ينشئ كل اختبار قاعدة مؤقتة باسم يبدأ بـ `training_test_` ثم يحذفها.

| المجموعة | العدد | ما تغطيه |
|---|---|---|
| اختبارات محلية | 16 | الكائنات، الجلسات، الطابور، البروتوكول |
| `RepositoryIT` | 7 | الجداول وعمليات DAO |
| `BusinessIT` | 11 | قواعد التسجيل والدرجات والصلاحيات |
| `ConcurrentMySqlIT` | 8 | التنافس على المقاعد والإلغاء والترقية |
| `NetworkIT` | 1 | عملاء متعددون عبر TCP، منهم طالبان على المقعد الأخير |

آخر تشغيل كامل في 28 ديسمبر 2026 على MySQL 8.0.46 وJDK 24: نجحت الاختبارات الـ 43 كلها.

### عرض قواعد الأعمال من الـ Console

</div>

```sh
mvn -q compile exec:java
mvn -q compile exec:java "-Dexec.args=--manual"
```

<div dir="rtl">

الأمر الأول ينفذ 14 فحصًا تلقائيًا، والثاني يفتح وضعًا يدويًا. يستخدم العرض قاعدة منفصلة باسم `training_system_demo` ومتغيرات `TRAINING_TEST_DB_*` نفسها.

## مطابقة متطلبات المشروع

| المتطلب | الحالة | التنفيذ |
|---|---|---|
| OOP والوراثة | مكتمل | `TrainingCourse` يرث منه `TechnicalWorkshop` و`CertificationCourse` |
| Multithreading وConcurrency | مكتمل | خيط لكل عميل، وقفل لكل دورة، وقفل صفوف في MySQL |
| Client-Server عبر TCP | مكتمل | `Server` و`ClientHandler` و`ServerConnection` |
| قاعدة بيانات وJDBC | مكتمل | 8 جداول مترابطة، `PreparedStatement`، ومعاملات |
| GUI | مكتمل | Swing للطالب والمدرّب والمشرف |
| Custom Exceptions | مكتمل | 8 استثناءات خاصة |
| Logging | مكتمل | Java Logging إلى ملف |
| ملف SQL | مكتمل | `database/schema.sql` |
| UML Class Diagram | يحتاج تحديثًا | صفحتا الشبكة والواجهات رُسمتا قبل كتابة الكود |
| ملف JAR | جزئي | يعمل بالأوامر الموضحة أعلاه، وليس JAR واحدًا يعمل بـ `java -jar` |

## القيود الحالية

- يعمل الخادم والعميل على الجهاز نفسه فقط، لأن العنوان `127.0.0.1` والمنفذ `5000` ثابتان في الكود.
- لا توجد شاشة لإنشاء الحسابات، وتغيير الأدوار من شاشة المشرف غير مفعّل عبر الشبكة.
- تعرض شاشة المستخدمين المدرّبين الذين لديهم دورات والطلاب المسجلين فقط. لذلك لا يظهر مدرّب جديد في نموذج الدورة قبل ربطه بدورة من SQL.
- يحفظ نموذج الدورة متطلبًا سابقًا واحدًا، ويقبل التواريخ دون وقت. اكتب التاريخ بصيغة `YYYY-MM-DD` مثل `2027-01-05`، فقد يظهر المثال معكوسًا في الشاشة.

## حل المشكلات

| المشكلة | الحل |
|---|---|
| `Startup failed: IllegalArgumentException` | عيّن `TRAINING_DB_URL` و`TRAINING_DB_USER` في نافذة الطرفية نفسها |
| `Startup failed: DataAccessException` | تأكد من تشغيل MySQL، ومن كلمة المرور، ومن تنفيذ `schema.sql` |
| `Startup failed: BindException` | المنفذ 5000 مستخدم، فأغلق الخادم السابق |
| «تعذر الاتصال» في العميل | شغّل الخادم قبل العميل |
| `Unknown collation: 'utf8mb4_0900_ai_ci'` | أنت متصل بـ MariaDB، فاستخدم MySQL 8 |
| `Public Key Retrieval is not allowed` | أضف `?allowPublicKeyRetrieval=true` إلى نهاية `TRAINING_DB_URL` للتشغيل المحلي |

## الوثائق

- [مخطط الكلاسات](docs/uml/TrainingSystem-Class-Diagram.drawio) (يُفتح في [app.diagrams.net](https://app.diagrams.net))
- [عقد خدمات الخلفية](docs/guides/backend-service-contract.md)
- [ملخص المحولات](docs/guides/TrainingSystem-Mapper-Summary.md)
- [مراجعة منطق الأعمال](docs/reports/Business-Logic-Final-Review.md)
- [تقرير تنفيذ طبقة البيانات](docs/reports/Qusay-Implementation-Report.md)

تصف التقارير حالة المشروع وقت كتابتها، وهذا الملف هو المرجع للحالة الحالية.

## فريق العمل

رقم المجموعة: `G__`

| العضو | الرقم الجامعي | المسؤولية |
|---|---|---|
| العضو 1 | — | Database وJDBC وDAO |
| العضو 2 | — | OOP وBusiness Logic وConcurrency |
| العضو 3 | — | TCP Server وClient وProtocol وLogging |
| العضو 4 | — | Swing GUI وControllers وIntegration |

</div>
