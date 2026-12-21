package server.concurrency;

import java.time.LocalDateTime;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * مدير قائمة الانتظار (FIFO) في الذاكرة لكل كورس كطبقة تنسيق سريعة
 * متوافقة مع قاعدة الترتيب: (joinedAt تصاعدياً ثم sequenceId تصاعدياً).
 *
 * ملاحظة:
 * - يجب استدعاء دواله داخل قفل الكورس عبر {@link CourseLockRegistry}
 *   أو الاعتماد على تزامنه الداخلي عند الاستخدام المستقل.
 * - المصدر الدائم للبيانات (Source of Truth) عند التوصيل مع MySQL هو جدول waitlist_entries.
 */
public final class EnrollmentQueueManager {

    public record WaitlistTicket(
            long sequenceId,
            long courseId,
            long studentId,
            LocalDateTime joinedAt
    ) {
        public WaitlistTicket {
            if (courseId <= 0 || studentId <= 0) {
                throw new IllegalArgumentException("معرّف الكورس والطالب يجب أن يكون موجباً.");
            }
            Objects.requireNonNull(joinedAt, "joinedAt مطلوب");
        }
    }

    private final ConcurrentHashMap<Long, Deque<WaitlistTicket>> queues = new ConcurrentHashMap<>();
    private final AtomicLong sequenceGenerator = new AtomicLong(0);

    private Deque<WaitlistTicket> queueFor(long courseId) {
        return queues.computeIfAbsent(courseId, id -> new ArrayDeque<>());
    }

    /**
     * يضيف طالباً إلى نهاية قائمة الانتظار إذا لم يكن موجوداً مسبقاً في نفس الكورس.
     */
    public WaitlistTicket enqueueIfAbsent(long courseId, long studentId, LocalDateTime joinedAt) {
        Objects.requireNonNull(joinedAt, "joinedAt مطلوب");
        Deque<WaitlistTicket> queue = queueFor(courseId);
        synchronized (queue) {
            for (WaitlistTicket existing : queue) {
                if (existing.studentId() == studentId) {
                    return existing;
                }
            }
            WaitlistTicket ticket = new WaitlistTicket(
                    sequenceGenerator.incrementAndGet(),
                    courseId,
                    studentId,
                    joinedAt
            );
            queue.addLast(ticket);
            return ticket;
        }
    }

    /**
     * يستخرج أقدم طالب في قائمة الانتظار وفق FIFO.
     */
    public Optional<WaitlistTicket> pollNext(long courseId) {
        Deque<WaitlistTicket> queue = queues.get(courseId);
        if (queue == null) {
            return Optional.empty();
        }
        synchronized (queue) {
            return Optional.ofNullable(queue.pollFirst());
        }
    }

    /**
     * يزيل طالباً محدداً من قائمة الانتظار (مثلاً عند الإلغاء أو الترقية من قاعدة البيانات).
     */
    public boolean remove(long courseId, long studentId) {
        Deque<WaitlistTicket> queue = queues.get(courseId);
        if (queue == null) {
            return false;
        }
        synchronized (queue) {
            return queue.removeIf(ticket -> ticket.studentId() == studentId);
        }
    }

    /**
     * يتحقق من وجود الطالب في قائمة الانتظار للكورس.
     */
    public boolean contains(long courseId, long studentId) {
        Deque<WaitlistTicket> queue = queues.get(courseId);
        if (queue == null) {
            return false;
        }
        synchronized (queue) {
            return queue.stream().anyMatch(ticket -> ticket.studentId() == studentId);
        }
    }

    /**
     * يرجع موقع الطالب (1-based) في قائمة الانتظار، أو Optional.empty() إن لم يكن موجوداً.
     */
    public Optional<Integer> positionOf(long courseId, long studentId) {
        Deque<WaitlistTicket> queue = queues.get(courseId);
        if (queue == null) {
            return Optional.empty();
        }
        synchronized (queue) {
            int pos = 1;
            for (WaitlistTicket ticket : queue) {
                if (ticket.studentId() == studentId) {
                    return Optional.of(pos);
                }
                pos++;
            }
            return Optional.empty();
        }
    }

    /**
     * يرجع لقطة غير قابلة للتعديل من قائمة الانتظار الحالية مرتبة FIFO.
     */
    public List<WaitlistTicket> snapshot(long courseId) {
        Deque<WaitlistTicket> queue = queues.get(courseId);
        if (queue == null) {
            return List.of();
        }
        synchronized (queue) {
            return List.copyOf(queue);
        }
    }

    public int size(long courseId) {
        Deque<WaitlistTicket> queue = queues.get(courseId);
        if (queue == null) {
            return 0;
        }
        synchronized (queue) {
            return queue.size();
        }
    }
}
