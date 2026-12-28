# تقرير قصي عن المرحلة الأولى

أُنجزت الأعمال القابلة للتحقق في 25 ديسمبر 2026 على main عند f66bcb0 قبل تعديل الخدمات. لم يتوفر ملفا TrainingSystem-Qusay-Implementation-Prompt-AR.md وTrainingSystem-Team-Review-AR.md في docs أو البحث المحلي أو تاريخ الفروع المتاحة. بالتالي لا يمكن قياس التطابق مع اختبارات قبول غير منشورة. استند التنفيذ إلى الطلب وعقد backend-service-contract.md وملخص TrainingSystem-Mapper-Summary.md وبنية MySQL الفعلية. استُخدم دليل الفريق ومراجعة PR1 المتاحان محلياً كمرجع إضافي.

## تاريخ المشروع

وضع قصي الكيانات وDTOs والمحولات في 63879c7 و7c88001 و3e629cf وbdfdc1f. أضاف Muhammad Sax الخدمات والاختبارات في b2954de ثم دعم تعدد الأدوار والقفل والانتظار في 21dbae4 ووثّق المحولات في 8923d38 وa2145ec. أبقيت التغييرات الأصلية واختبار الفريق. لم يُنفذ push أو merge.

## الملفات المعدلة

> يصف هذا القسم التنفيذ وقت المرحلة الأولى. انتقل الاتصال لاحقاً إلى `server.database.DatabaseConnection`، وإدارة المعاملات إلى `JdbcTransactionRunner`، وتنفيذ الاستعلامات إلى `JdbcHelper`. يوضح [عقد الخدمات](../guides/backend-service-contract.md#فصل-jdbc-عن-استعلامات-المشروع) توزيع المسؤوليات الحالي.

- pom.xml يضيف Connector/J 9.7.0 وJUnit Jupiter 6.0.3 وSurefire وFailsafe مع ملف التشغيل mysql-it. بقي الإصدار 21.
- تحت src/main/java/server/entity أصبحت حقول User.java وStudent.java وInstructor.java وEnrollment.java نهائية مع فحص المعرّفات والأطوال والمراجع والدرجة عند البناء. يقبل التخصص والدرجة NULL. لا يُقرّب الكود درجة زائدة الدقة.
- تحت src/main/java/server/dao نُفذت الملفات الأربعة الفارغة. يفتح DatabaseConnection.java اتصالاً مستقلاً لكل معاملة بمستوى READ_COMMITTED، ويعيده من unwrap ويدير commit وrollback وإغلاق الموارد. يستخدم UserDAO.java ربطاً يسارياً للصفات الثلاث ويدعم قراءة ملفات الطالب والمدرب. يحول CourseDAO.java النوعين ويقرأ الكشف والمتطلبات واسم المدرب ويعد ENROLLED فقط. ينفذ EnrollmentDAO.java أقفال الكورس والتسجيل والتذاكر وصف الإدارة ويحتفظ بوقت التسجيل عند الإلغاء. يعيد تفعيل الصف الملغى بتوقيت جديد ويمسح درجته. جميع القيم المتغيرة في استعلامات البيانات مربوطة عبر PreparedStatement.

## الملفات الجديدة

- .gitignore يستبعد target فقط.
- database/schema.sql يحتوي تعريفات الجداول الثمانية بالترتيب من SHOW CREATE TABLE في training_system_simple دون بيانات أو أوامر حذف أو اختيار قاعدة.
- src/main/java/server/exception/DataAccessException.java يحفظ سبب SQLException ويعرض رسالة عامة.
- تحت src/test/java/server أضيف ModelTest.java للكيانات والتحويل والتسلسل، وservice/TeamRegressionTest.java لتشغيل main الأصلي، وdao/MySqlFixture.java لإنشاء قاعدة جديدة باسم عشوائي لكل اختبار وحذف القاعدة التي أنشأها الاختبار وحدها، وdao/RepositoryIT.java لاختبار المستودعات والخدمات على MySQL.

## القياس والأدلة

الأرقام تقيس العناصر المنجزة أو الاختبارات الناجحة ضمن القائمة المحددة هنا. لا تقيس تغطية الأسطر أو المطابقة للمستندين الغائبين.

| المكوّن | المنجز ضمن النطاق المتاح | الدليل |
|---|---|---|
| Entities | 7/7، 100% | ModelTest وقراءة نوعي الكورس والملفات والتسجيل من MySQL |
| DTOs | 4/4، 100% | تسلسل وقراءة StudentDTO مع UserDTO وCourseDTO وEnrollmentDTO دون الهاش |
| Mappers | 4/4، 100% | الاسم والمعرّفات ونوع الكورس وحدود النافذة والحالات الثلاث وNULL والصفر |
| JDBC | 3/3، 100% | فتح اتصال، ربط المعاملات، إغلاق الموارد في rollbackAndConnectionLifecycle واختبارات القراءة |
| DAO | 21/21، 100% | دالتا AuthRepository وخمس CourseRepository وأربع عشرة EnrollmentRepository |
| Database Integration | 8/8، 100% | جداول users وstudents وinstructors وadmins وtraining_courses وcourse_prerequisites وenrolled_trainees وwaitlist_entries |
| Transaction Management | 3/3، 100% | نجاح الحفظ والتراجع بعد مفتاح مكرر والتراجع بعد استثناء من التطبيق |
| Unit Testing | 4/4، 100% | 3 اختبارات نموذج وغلاف واحد يشغّل 10 سيناريوهات أصلية |
| Integration Testing | 6/6، 100% | joinsAndNullableRoles، coursesAndPrerequisites، cancelAndReactivate، waitlistFifoAndDeletes، rollbackAndConnectionLifecycle، servicesUseRealRepositories |

نفّذت على Temurin 21.0.12.1 وMaven 3.10.0 وMySQL 9.7.1 الأمر التالي بعد تعريف TRAINING_TEST_DB_USER وحسب الحاجة TRAINING_TEST_DB_PASSWORD في البيئة.

```sh
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
mvn -Pmysql-it clean verify
```

انتهى البناء بنجاح الساعة 21:33:24 بتوقيت طرابلس. أبلغ Surefire عن 4 وFailsafe عن 6 دون فشل أو أخطاء أو تخطٍ. طبع الاختبار الأصلي ALL_TESTS_PASSED (10/10). ملفات XML في target/surefire-reports وtarget/failsafe-reports تتجدد مع التشغيل. بعد الاختبارات لم تبق قاعدة مؤقتة. لم تُكتب بيانات في قاعدة المشروع.

## الحدود

لم تتطلب DTOs والمحولات تغيير حقولها. لا يتضمن DTO المستخدم الهاش ولا الأدوار الداخلية. لم تُختبر واجهات أو شبكة. بقيت مراجعة توقيت قفل MySQL وصلاحية سياق الجلسة وتغيير السعة والدرجات للمرحلة الثانية. الكود لا يشغّل ترحيلاً تلقائياً لقاعدة موجودة.
