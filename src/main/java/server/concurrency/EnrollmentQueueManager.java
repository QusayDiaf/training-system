package server.concurrency;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.HashSet;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * مدير حالة التزامن لكل كورس تدريبي (courseId) باستخدام:
 * - {@link AtomicInteger} لعدد المقاعد المتاحة.
 * - {@link ConcurrentLinkedQueue} لقائمة الانتظار (FIFO) بمعرّف تذكرة MySQL نفسه.
 *
 * ملاحظات مهمة:
 * - يجب استدعاء دوال التعديل داخل قفل الكورس عبر {@link CourseLockRegistry}
 *   وبعد نجاح commit المعاملة فقط.
 * - قاعدة البيانات (training_courses / enrolled_trainees / waitlist_entries)
 *   تبقى المصدر الدائم للحقيقة والاستعادة عند أول تشغيل أو عند وسم الحالة كغير متزامنة.
 */
public final class EnrollmentQueueManager {

    public record WaitlistTicket(
            long id,
            long courseId,
            long studentId,
            LocalDateTime joinedAt
    ) {
        public WaitlistTicket {
            if (id <= 0 || courseId <= 0 || studentId <= 0) {
                throw new IllegalArgumentException("المعرّفات (id, courseId, studentId) يجب أن تكون موجبة.");
            }
            Objects.requireNonNull(joinedAt, "joinedAt مطلوب.");
        }
    }

    private static final class CourseState {
        final AtomicInteger availableSeats;
        final ConcurrentLinkedQueue<WaitlistTicket> waitlist;

        CourseState(int initialAvailableSeats, List<WaitlistTicket> orderedTickets) {
            this.availableSeats = new AtomicInteger(initialAvailableSeats);
            this.waitlist = new ConcurrentLinkedQueue<>(orderedTickets);
        }
    }

    private final ConcurrentHashMap<Long, CourseState> states = new ConcurrentHashMap<>();

    /**
     * يهيئ أو يعيد مزامنة حالة الكورس (المقاعد المتاحة + قائمة الانتظار مرتبة بـ id ASC) من قاعدة البيانات.
     */
    public void initializeCourseState(long courseId, int availableSeats, List<WaitlistTicket> orderedTickets) {
        validateCourseId(courseId);
        Objects.requireNonNull(orderedTickets, "orderedTickets مطلوبة.");
        if (availableSeats < 0) {
            throw new IllegalArgumentException("availableSeats لا يمكن أن يكون سالباً.");
        }
        List<WaitlistTicket> tickets = List.copyOf(orderedTickets);
        var students = new HashSet<Long>();
        long previous = 0;
        for (var ticket : tickets) {
            if (ticket.courseId() != courseId || ticket.id() <= previous || !students.add(ticket.studentId())) {
                throw new IllegalArgumentException("ترتيب قائمة الانتظار أو بياناتها غير صالحة.");
            }
            previous = ticket.id();
        }
        states.put(courseId, new CourseState(availableSeats, tickets));
    }

    public boolean needsReload(long courseId) {
        return !states.containsKey(courseId);
    }

    /**
     * يسم حالة الكورس كغير متزامنة لإعادة تحميلها من قاعدة البيانات في الطلب التالي.
     */
    public void markDirty(long courseId) {
        states.remove(courseId);
    }

    public Optional<Integer> getAvailableSeats(long courseId) {
        CourseState state = states.get(courseId);
        if (state == null) {
            return Optional.empty();
        }
        return Optional.of(state.availableSeats.get());
    }

    /**
     * ينقص المقاعد المتاحة بمقدار 1 بعد نجاح commit لتسجيل جديد.
     */
    public void decrementAvailableSeats(long courseId) {
        CourseState state = states.get(courseId);
        if (state != null) {
            state.availableSeats.updateAndGet(current -> Math.max(0, current - 1));
        }
    }

    /**
     * يزيد المقاعد المتاحة بمقدار 1 بعد نجاح commit لإلغاء بدون ترقية.
     */
    public void incrementAvailableSeats(long courseId, int capacity) {
        CourseState state = states.get(courseId);
        if (state != null) {
            if (capacity <= 0) throw new IllegalArgumentException("Invalid capacity");
            state.availableSeats.updateAndGet(current -> current >= capacity ? capacity : current + 1);
        }
    }

    /**
     * يضيف تذكرة انتظار (بمعرّف قاعدة البيانات) إلى نهاية الطابور إذا لم تكن موجودة مسبقاً.
     */
    public void enqueueIfAbsent(long courseId, long ticketId, long studentId, LocalDateTime joinedAt) {
        validateCourseId(courseId);
        CourseState state = states.get(courseId);
        if (state == null) {
            throw new IllegalStateException("حالة الكورس غير مهيأة قبل إضافة تذكرة الانتظار: " + courseId);
        }
        long last = 0;
        for (WaitlistTicket existing : state.waitlist) {
            last = existing.id();
            if (existing.studentId() == studentId) {
                return;
            }
        }
        if (ticketId <= last) throw new IllegalArgumentException("Ticket order must be increasing");
        state.waitlist.offer(new WaitlistTicket(ticketId, courseId, studentId, joinedAt));
    }

    /**
     * يستخرج أقدم تذكرة انتظار (FIFO).
     */
    public Optional<WaitlistTicket> pollNext(long courseId) {
        CourseState state = states.get(courseId);
        return state == null ? Optional.empty() : Optional.ofNullable(state.waitlist.poll());
    }

    public Optional<WaitlistTicket> peekFirst(long courseId) {
        CourseState state = states.get(courseId);
        return state == null ? Optional.empty() : Optional.ofNullable(state.waitlist.peek());
    }

    public boolean remove(long courseId, long studentId) {
        CourseState state = states.get(courseId);
        if (state == null) {
            return false;
        }
        return state.waitlist.removeIf(ticket -> ticket.studentId() == studentId);
    }

    public boolean contains(long courseId, long studentId) {
        CourseState state = states.get(courseId);
        if (state == null) {
            return false;
        }
        return state.waitlist.stream().anyMatch(ticket -> ticket.studentId() == studentId);
    }

    /**
     * يرجع موقع الطالب (1-based) في قائمة الانتظار، أو Optional.empty() إن لم يكن موجوداً.
     */
    public Optional<Integer> positionOf(long courseId, long studentId) {
        CourseState state = states.get(courseId);
        if (state == null) {
            return Optional.empty();
        }
        int position = 1;
        for (WaitlistTicket ticket : state.waitlist) {
            if (ticket.studentId() == studentId) {
                return Optional.of(position);
            }
            position++;
        }
        return Optional.empty();
    }

    public List<WaitlistTicket> snapshot(long courseId) {
        CourseState state = states.get(courseId);
        if (state == null) {
            return List.of();
        }
        return List.copyOf(state.waitlist);
    }

    public int size(long courseId) {
        CourseState state = states.get(courseId);
        return state == null ? 0 : state.waitlist.size();
    }

    private static void validateCourseId(long courseId) {
        if (courseId <= 0) {
            throw new IllegalArgumentException("courseId يجب أن يكون رقماً موجباً.");
        }
    }
}
