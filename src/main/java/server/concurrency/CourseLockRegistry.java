package server.concurrency;

import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.locks.ReentrantLock;

/**
 * سجل أقفال عادل (Fair ReentrantLock) لكل كورس تدريبي (courseId).
 *
 * ملاحظة عقد الربط مع قاعدة البيانات:
 * - يرتبط مباشرة بجدول training_courses (id) بدون دفعات منفصلة.
 */
public final class CourseLockRegistry {

    private final ConcurrentHashMap<Long, ReentrantLock> locks = new ConcurrentHashMap<>();

    /**
     * يرجع القفل الخاص بالكورس المحدد (ينشئه ذرياً عند أول استخدام).
     */
    public ReentrantLock getLock(long courseId) {
        if (courseId <= 0) {
            throw new IllegalArgumentException("courseId يجب أن يكون رقماً موجباً.");
        }
        return locks.computeIfAbsent(courseId, id -> new ReentrantLock(true));
    }

    /**
     * ينفّذ عملية ترجع قيمة داخل القفل الخاص بالكورس ويضمن تحريره دائماً.
     */
    public <T> T executeWithLock(long courseId, CheckedSupplier<T> action) {
        Objects.requireNonNull(action, "action مطلوب");
        ReentrantLock lock = getLock(courseId);
        try {
            lock.lockInterruptibly();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new java.util.concurrent.CancellationException("أُلغي انتظار قفل الكورس.");
        }
        try {
            return action.get();
        } finally {
            lock.unlock();
        }
    }

    /**
     * ينفّذ عملية بدون قيمة مرجعة داخل القفل الخاص بالكورس ويضمن تحريره دائماً.
     */
    public void runWithLock(long courseId, Runnable action) {
        Objects.requireNonNull(action, "action مطلوب");
        executeWithLock(courseId, () -> {
            action.run();
            return null;
        });
    }

    public int trackedCourseCount() {
        return locks.size();
    }

    @FunctionalInterface
    public interface CheckedSupplier<T> {
        T get();
    }
}
