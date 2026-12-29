<div dir="rtl">

# كايروس | نظام التسجيل في الدورات وورش العمل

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
| المشرف | إنشاء الدورات وتعديلها، عرض المسجلين، إلغاء تسجيل طالب، عرض جميع الحسابات وإدارة صلاحياتها |

يمكن للحساب الواحد أن يجمع أكثر من صفة، ويمكن التبديل بين الصفات من قائمة الحساب أعلى اليسار.

## التقنيات

| الجزء | التقنية |
|---|---|
| اللغة | Java 21 |
| البناء | Maven |
| قاعدة البيانات | MySQL 8 أو 9 عبر JDBC (Connector/J 8.3.0) |
| الشبكة | TCP Sockets مع Object Streams |
| الواجهة | Swing وFlatLaf وخط المراعي |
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
├── library/                    MySQL Connector/J 8.3.0
├── packaging/                  Desktop packaging scripts and icons
├── src/main/java/
│   ├── desktop/               DesktopMain, MySQL settings and startup
│   ├── client/
│   │   ├── controller/        AppController, TrainingGateway
│   │   ├── network/           NetworkClientMain, ServerConnection
│   │   ├── view/              Swing screens
│   │   └── ClientMain.java    Swing client over TCP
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
│   │   └── ServerMain.java    TCP server and local setup
│   └── shared/
│       ├── dto/               Data sent between client and server
│       └── protocol/          Action, Request, Response, Wire
└── src/test/java/             Unit and MySQL integration tests
```

<div dir="rtl">

يوضح المخطط مسار الطلب من الواجهة إلى قاعدة البيانات.

</div>

```mermaid
flowchart LR
    A[Swing Views] --> B[AppController]
    B --> C[ServerConnection]
    C <-->|TCP 15050| D[ClientHandler]
    D --> E[RequestHandler]
    E --> F[Services]
    F --> G[DAO / JDBC]
    G --> H[(MySQL)]
```

<div dir="rtl">

## التشغيل خطوة بخطوة

### تطبيق سطح المكتب

| النظام | التشغيل |
|---|---|
| macOS على Apple Silicon | افتح `Kairos.app`، أو فك ضغط `Kairos-macOS-arm64.zip` ثم افتح التطبيق. |
| Windows x64 | فك ضغط `Kairos-Windows-x64.zip` بالكامل ثم افتح `Kairos.exe` من مجلد Kairos. أبقِ المجلدين `app` و`runtime` بجانبه. |
| Linux وأنظمة سطح المكتب الأخرى | استخدم Java 21 أو أحدث مع واجهة رسومية وشغّل `java -jar Kairos.jar`. |

تحتوي حزم macOS وWindows على Java. يستخدم تطبيق سطح المكتب خادماً خاصاً داخل العملية نفسها على منفذ محلي مؤقت. يتصل مباشرة بخدمة MySQL عبر برنامج التشغيل المرفق. لا يلزم تشغيل خادم Java آخر. لا تتضمن الحزم خادم MySQL أو بيانات اعتماد أو حسابات جاهزة.

1. يستخدم التطبيق قاعدة `training_system_simple` على `127.0.0.1` والمنفذ `3306` افتراضياً. من جهاز جديد أدخل اسم مستخدم MySQL وكلمة مروره والمنفذ. يمكن تذكر إعدادات الاتصال في ملف `~/.kairos/mysql.properties` على حساب الجهاز. يحفظ الخيار كلمة مرور قاعدة البيانات في ملف محلي غير مشفّر. تجنب استخدامه على حساب مشترك أو توزيع الملف.
2. إذا أردت مشاركة البيانات استخدم عنوان خادم MySQL نفسه من كل جهاز، بحسابات محدودة الصلاحيات. يتطلب الاتصال بعنوان غير محلي شهادة TLS موثوقة مطابقة لاسم الخادم. يشير `127.0.0.1` إلى الجهاز الحالي فقط. يمكن استخدام نفق SSH إلى خادم قاعدة البيانات بدل الاتصال المباشر. يمكن تحديد رابط JDBC بمتغير البيئة `TRAINING_DB_URL` مع `TRAINING_DB_USER` و`TRAINING_DB_PASSWORD`.
3. عند خلوّ قاعدة البيانات تُجهّز الجداول من [ملف المشروع](database/schema.sql). التسجيل من واجهة الدخول ينشئ حساب طالب فقط حتى على قاعدة فارغة. يهيئ مسؤول القاعدة أول مشرف من الطرفية باستخدام أمر إعداد الخادم الموضح أدناه. يختلف حساب المشرف عن حساب اتصال MySQL. لا تُدخل كلمة مرور قاعدة البيانات في نموذج المشرف.
4. يمكن للمشرف إنشاء حساب طالب أو مدرّب مباشرة من صفحة «المستخدمون». يمكن ضبط `KAIROS_MODE=client` لتشغيل الواجهة فقط مع خادم Java منفصل عبر المنفذ المحلي `15050`.

### بناء الحزم

- نفّذ `mvn clean package` باستخدام JDK 21 وMaven 3.9 أو أحدث. ينتج عن ذلك `target/Kairos.jar` للتطبيق الكامل وملفان لتشغيل العميل والخادم بصورة منفصلة. من IntelliJ شغّل `desktop.DesktopMain` أو استخدم `mvn -Pdesktop compile exec:java`. يشغّل `Kairos.command` تطبيق سطح المكتب من المصدر على الماك.
- يستخدم Maven إصدار MySQL Connector/J 8.3.0 الموجود في `library/mysql-connector-j-8.3.0.jar`. لتثبيت النسخة المحلية في مستودع Maven نفذ `mvn install:install-file -Dfile=library/mysql-connector-j-8.3.0.jar -DgroupId=com.mysql -DartifactId=mysql-connector-j -Dversion=8.3.0 -Dpackaging=jar -DgeneratePom=true`.
- شغّل `packaging/mac.sh` على الماك لإنتاج حزمة بمعمارية الجهاز. لإنتاج حزمة ويندوز من macOS أو Linux استخدم `packaging/windows.sh /path/to/windows-jdk-21` مع نسخة Temurin الخاصة بويندوز x64 بعد فك الضغط وأدوات JDK 21 المحلية. يستخدم السكربت مشغّل Windows الرسومي الرسمي من jpackage وبيئة Windows ينتجها jlink.

### تشغيل منفصل على أي نظام

نفّذ `mvn clean package` من جذر المشروع باستخدام Java 21 أو أحدث وMaven 3.9 أو أحدث. جهّز قاعدة MySQL مخصصة فارغة، مثل `CREATE DATABASE training_system_simple CHARACTER SET utf8mb4;`، أو استخدم قاعدة المشروع القائمة بعد أخذ نسخة احتياطية. لا تستخدم MariaDB.

| المتغير | الإعداد |
|---|---|
| `TRAINING_DB_URL` | مسار JDBC مثل `jdbc:mysql://127.0.0.1:3306/training_system_simple` |
| `TRAINING_DB_USER` | اسم مستخدم MySQL المخصص للقاعدة |
| `TRAINING_DB_PASSWORD` | كلمة مرور مستخدم MySQL، تُضبط في بيئة الخادم |
| `TRAINING_PORT` | اختياري، منفذ TCP للعميل والخادم، وقيمته الافتراضية `15050` |

يحتاج الإعداد إلى صلاحيات إنشاء الجداول والمفاتيح الخارجية على القاعدة الفارغة. يحتاج التشغيل إلى القراءة والإضافة والتعديل والحذف. بعد ضبط متغيرات الخادم شغّل الأمرين التاليين من الطرفية. ينشئ الأول الجداول من `database/schema.sql` عند خلوّ القاعدة، ويطلب بيانات أول مشرف إن لم يوجد مشرف فيها. يتوقف إذا وجد مخططاً ناقصاً. لا يضيف بيانات تدريبية.

</div>

```sh
java -jar target/training-server.jar --setup
java -jar target/training-server.jar
```

<div dir="rtl">

شغّل `java -jar target/training-client.jar` من نافذة أخرى. يمكن فتح عدة عملاء. من IntelliJ شغّل `server.ServerMain` بمتغيرات الخادم بعد الإعداد ثم `client.ClientMain`. يمكن أيضاً استخدام `mvn compile exec:java` للخادم و`mvn -Pclient compile exec:java` للعميل. جميع مسارات الدخول تستخدم الشبكة.

## تجربة النظام

1. ينشئ كل مستخدم حساب طالب من [إنشاء حساب](docs/client/signup.png). بعد النجاح يعود إلى [تسجيل الدخول](docs/client/login.png) والبريد معبّأ.
2. افتح صفحة «المستخدمون» من [لوحة المشرف](docs/client/admin.png) وحدّد الحساب الذي تريد منحه صفة مدرّب. بعد الحفظ يحتاج المستخدم إلى تسجيل الدخول مجدداً. يمكنه التبديل من قائمة الحساب إذا احتفظ بصفة الطالب.
3. أنشئ [دورة](docs/client/course-form.png) وحدّد المدرّب والمقاعد والمواعيد بصيغة `2027-01-05 09:00:00`. يمكن اختيار أكثر من متطلب سابق.
4. يسجّل الطالب من [استكشف الدورات](docs/client/catalog.png) ويتابع حالته ودرجاته من [لوحة الطالب](docs/client/dashboard.png). يرصد المدرّب الدرجة ويؤكد الإكمال من [كشف الطلاب](docs/client/roster.png).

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

يمر طلب التسجيل أو الإلغاء بالخطوات التالية.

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
| الحساب | `REGISTER_STUDENT`, `LOGIN`, `LOGOUT`, `GET_CURRENT_USER` |
| الدورات | `GET_COURSES`, `GET_COURSE_BY_ID`, `GET_PREREQUISITES` |
| الطالب | `ENROLL`, `CANCEL_ENROLLMENT`, `GET_MY_ENROLLMENTS`, `GET_WAITLIST_POSITION` |
| المدرّب | `GET_ROSTER`, `GRADE`, `COMPLETE` |
| المشرف | `GET_ROSTER`, `REMOVE_STUDENT`, `SAVE_COURSE`, `GET_USERS`, `CREATE_STUDENT`, `CREATE_TRAINER`, `CHANGE_ROLES` |

| الاستثناء | رمز الخطأ |
|---|---|
| `UnauthorizedActionException` | `UNAUTHORIZED_ACTION` |
| `ResourceNotFoundException` | `RESOURCE_NOT_FOUND` |
| `RegistrationClosedException` | `REGISTRATION_CLOSED` |
| `PrerequisiteMissingException` | `PREREQUISITE_MISSING` |
| `TraineeAlreadyEnrolledException` | `STUDENT_ALREADY_ENROLLED` |
| `CourseCapacityFullException` | `COURSE_CAPACITY_FULL` |
| `InvalidCourseException` | `INVALID_COURSE` |
| `AccountException` | `ACCOUNT_ERROR` |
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

يكتب الخادم المنفصل الاتصالات والعمليات والأخطاء في مجلد المستخدم.

- **Windows** `%USERPROFILE%\training-system-logs\server-0.log`
- **macOS / Linux** `~/training-system-logs/server-0.log`

يُدوَّر السجل على 4 ملفات، حجم كل منها 1 ميجابايت تقريبًا. لا يحتوي على كلمات المرور.

## الاختبارات

- يشغّل `mvn test` اختبارات الواجهات والنماذج والجلسات والبروتوكول دون قاعدة بيانات. تبقى بيانات الاختبار في `src/test` خارج ملفّي التشغيل.
- يشغّل `mvn -Pmysql-it clean verify` الاختبارات الكاملة. اضبط `TRAINING_TEST_DB_USER` و`TRAINING_TEST_DB_PASSWORD` و`TRAINING_TEST_DB_PORT` لنسخة MySQL محلية مخصصة للاختبارات. المنفذ الافتراضي 3306. يحتاج حساب الاختبارات إلى إنشاء قواعد مؤقتة وحذفها. يبدأ اسم كل منها بـ `training_test_`.
- شملت المراجعة على Java 21 وMySQL 9.7.1 عدد 25 اختباراً محلياً و29 اختبار تكامل، إضافة إلى تجربة الواجهة على Java 26.

## مطابقة متطلبات المشروع

| المتطلب | الحالة | التنفيذ |
|---|---|---|
| OOP والوراثة | مكتمل | `TrainingCourse` يرث منه `TechnicalWorkshop` و`CertificationCourse` |
| Multithreading وConcurrency | مكتمل | خيط لكل عميل، وقفل لكل دورة، وقفل صفوف في MySQL |
| Client-Server عبر TCP | مكتمل | `Server` و`ClientHandler` و`ServerConnection` |
| قاعدة بيانات وJDBC | مكتمل | 8 جداول مترابطة، `PreparedStatement`، ومعاملات |
| GUI | مكتمل | Swing للطالب والمدرّب والمشرف |
| Custom Exceptions | مكتمل | 9 استثناءات خاصة |
| Logging | مكتمل | Java Logging إلى ملف |
| ملف SQL | مكتمل | `database/schema.sql` |
| UML Class Diagram | مكتمل | مخطط المكونات الرئيسية في `docs/uml` |
| ملف JAR | مكتمل | `training-server.jar` و`training-client.jar`، ويعملان بـ `java -jar` |

## القيود الحالية

- يعمل اتصال TCP داخل الجهاز عبر `127.0.0.1`. للاتصال من جهاز آخر استخدم نفق SSH محلياً إلى منفذ الخادم. لا تعرّض منفذ التطبيق مباشرة للإنترنت.
- لا يستطيع المشرف تعديل صلاحياته بنفسه أو حذف صفة مرتبطة بدورات أو تسجيلات محفوظة. لا تمنح شاشة التسجيل العام صلاحيات إدارية.
- تغيير الصلاحيات يُنهي جلسات الحساب المعدّل. إلغاء طلب انتظار يزيله من الطابور، وإلغاء تسجيل فعلي يبقى في السجل إلى حين إعادة التسجيل.

## حل المشكلات

| المشكلة | الإجراء |
|---|---|
| منفذ مشغول | أغلق النسخة الأخرى أو اضبط `TRAINING_PORT` في الطرفين. المنفذ 5000 قد يكون محجوزاً على macOS. |
| تعذّر تشغيل قاعدة البيانات المحلية | تأكد من أن خدمة MySQL تعمل وأن المستخدم يملك صلاحيات الوصول إلى جداول `training_system_simple` الثمانية. |
| تعذّر الاتصال بالخادم | تأكد من ظهور `Listening on` في سجل الخادم وتطابق المنفذ. لا يحتاج العميل متغيرات اتصال MySQL. |
| لا يوجد مدرّب في نموذج الدورة | سجّل حساباً جديداً وامنحه صفة مدرّب من حساب المشرف. |

## الوثائق

- [مخطط الكلاسات](docs/uml/TrainingSystem-Class-Diagram.drawio) (يُفتح في [app.diagrams.net](https://app.diagrams.net))
- [عقد خدمات الخلفية](docs/guides/backend-service-contract.md)
- [ملخص المحولات](docs/guides/TrainingSystem-Mapper-Summary.md)
- [مراجعة منطق الأعمال](docs/reports/Business-Logic-Final-Review.md)
- [تقرير تنفيذ طبقة البيانات](docs/reports/Qusay-Implementation-Report.md)

تصف التقارير حالة المشروع وقت كتابتها، وهذا الملف هو المرجع للحالة الحالية.

## فريق العمل

| العضو | الرقم الجامعي | المسؤولية |
|---|---|---|
| Qusay Diaf | — | Database وJDBC وDAO |
| Muhammad Sax | — | OOP وBusiness Logic وConcurrency |
| Qusay Elmoghraby | — | TCP Server وClient وProtocol وLogging |
| Mohamed Almezwghi | — | Swing GUI وControllers وIntegration |

</div>
