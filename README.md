# training-system

## تجربة خدمات السيرفر في MySQL

شغّل MySQL المحلي واستعمل Java 21. في IntelliJ حدّث مشروع Maven ثم شغّل `server.ServerMain`. في الطرفية من جذر المشروع يمكنك تشغيل أحد الأمرين.

```sh
# تجربة تلقائية تطبع نتيجة كل قاعدة
mvn -q compile exec:java

# تجربة يدوية تبدأ بدورات بلا تسجيلات
mvn -q compile exec:java -Dexec.args=--manual
```

يشغّل البرنامج خدمات المصادقة والكورسات والتسجيل محلياً من دون TCP أو Swing. يستخدم فقط `training_system_demo` على `127.0.0.1` ويتجاهل `TRAINING_DB_URL`. يحتاج أول تشغيل إلى صلاحيات إنشاء قاعدة التجربة وجداولها. الإعداد المحلي الافتراضي هو المنفذ 3306 والمستخدم root. لتخصيص الاتصال عيّن `TRAINING_TEST_DB_PORT` و`TRAINING_TEST_DB_USER` و`TRAINING_TEST_DB_PASSWORD` في بيئة التشغيل. يفضّل تخصيص حساب للتجربة بصلاحيات على هذه القاعدة وحدها.

كل تشغيل يحفظ دفعة جديدة تضم مشرفاً ومدرّبين وثلاثة طلاب وأربع دورات. يظهر رمز الدفعة في عنوان كل دورة وفي إيميلات الحسابات. يولّد البرنامج كلمة مرور مؤقتة للدفعة ويخزن تجزئة BCrypt فقط. لا يحذف الدفعات السابقة. إدارة الدورات مفعّلة للمشرف في التجربة فقط.

## تجربة يدوية

اكتب الأوامر منفردة في الـConsole. الرقم الأول للطالب والثاني للدورة حسب ترتيب العرض. معرّفات MySQL الفعلية تظهر بجانب الأسماء للمراجعة.

```text
enroll 1 2
enroll 1 1
grade 1 1 88.25
finish 1 1
enroll 1 2
```

يرفض الطلب الأول لغياب المتطلب. بعد تسجيل سالم في الأساسيات ورصد درجته وإكماله للدورة، يُقبل الطلب الأخير. ينفذ البرنامج التقييم والإكمال بصفة مدرّب الدورة.

```text
enroll 1 3
enroll 2 3
enroll 3 3
cancel 1 3
list
exit
```

لدورة JDBC مقعد واحد. عند إلغاء سالم تترقى مريم ويبقى علي أول المنتظرين. جرّب أيضاً `enroll 1 4` قبل الخروج للتحقق من رفض التسجيل في دورة مغلقة.

## مراجعة النتائج في DBeaver

حدّث قائمة قواعد البيانات ثم شغّل الاستعلام التالي لعرض التسجيلات والانتظار، بدءاً بأحدث الدورات. يمكنك تصفية العنوان برمز الدفعة الذي طُبع عند التشغيل.

```sql
USE training_system_demo;

SELECT c.id, c.title, u.first_name, r.status, r.final_score, r.ticket_id
FROM training_courses c
JOIN (
    SELECT course_id, student_id, status, final_score, NULL AS ticket_id
    FROM enrolled_trainees
    UNION ALL
    SELECT course_id, student_id, 'WAITLISTED', NULL, id
    FROM waitlist_entries
) r ON r.course_id = c.id
JOIN students s ON s.id = r.student_id
JOIN users u ON u.id = s.user_id
ORDER BY c.id DESC, r.ticket_id, s.id;
```

لتشغيل اختبارات المشروع الكاملة عيّن `TRAINING_TEST_DB_USER` لحساب اختبار يستطيع إنشاء قواعد مؤقتة وحذفها وتشغيل المشغّلات، ثم نفّذ `mvn -Pmysql-it clean verify`. تستخدم هذه الاختبارات قواعد منفصلة عن قاعدة العرض.
