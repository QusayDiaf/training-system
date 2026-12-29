package server.security;

import server.exception.UnauthorizedActionException;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * مدير الجلسات النشطة على السيرفر (Thread-Safe).
 * يربط كل رمز جلسة عشوائي بسياق المستخدم الموثّق مع فرض انتهاء زمني للجلسة.
 */
public final class SessionManager {

    private static final int TOKEN_BYTES = 32;
    private static final Duration DEFAULT_MAX_LIFETIME = Duration.ofHours(2);
    private static final Duration DEFAULT_IDLE_TIMEOUT = Duration.ofMinutes(30);

    private record StoredSession(SessionContext context, Instant lastAccessedAt) {}

    private final ConcurrentHashMap<String, StoredSession> sessions = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();
    private final Clock clock;
    private final Duration maxLifetime;
    private final Duration idleTimeout;

    public SessionManager() {
        this(Clock.systemUTC(), DEFAULT_MAX_LIFETIME, DEFAULT_IDLE_TIMEOUT);
    }

    public SessionManager(Clock clock, Duration maxLifetime, Duration idleTimeout) {
        this.clock = Objects.requireNonNull(clock, "clock مطلوب.");
        this.maxLifetime = Objects.requireNonNull(maxLifetime, "maxLifetime مطلوب.");
        this.idleTimeout = Objects.requireNonNull(idleTimeout, "idleTimeout مطلوب.");
        if (maxLifetime.isNegative() || maxLifetime.isZero()) {
            throw new IllegalArgumentException("maxLifetime يجب أن يكون أكبر من الصفر.");
        }
        if (idleTimeout.isNegative() || idleTimeout.isZero()) {
            throw new IllegalArgumentException("idleTimeout يجب أن يكون أكبر من الصفر.");
        }
    }

    /**
     * ينشئ جلسة جديدة بالصفات المستقلة (طالب/أستاذ/مشرف) ويعيد كائن SessionContext.
     */
    public SessionContext createSession(
            long userId,
            String email,
            Long studentId,
            Long instructorId,
            boolean isAdmin
    ) {
        String token = generateToken();
        Instant now = clock.instant();
        SessionContext context = new SessionContext(
                this, token,
                userId,
                email,
                studentId,
                instructorId,
                isAdmin,
                now
        );
        if (sessions.putIfAbsent(token, new StoredSession(context, now)) != null) {
            throw new IllegalStateException("Session identifier collision");
        }
        return context;
    }

    /**
     * يجلب الجلسة إن كانت نشطة وغير منتهية، ويحدّث وقت آخر وصول.
     */
    public Optional<SessionContext> findSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        StoredSession active = sessions.computeIfPresent(sessionId, (key, stored) -> {
            Instant now = clock.instant();
            if (isExpired(stored, now)) return null;
            return new StoredSession(stored.context(), now);
        });
        return Optional.ofNullable(active).map(StoredSession::context);
    }

    /**
     * يجلب الجلسة النشطة وغير المنتهية أو يرمي UnauthorizedActionException.
     */
    public SessionContext requireSession(String sessionId) {
        return findSession(sessionId)
                .orElseThrow(() -> new UnauthorizedActionException("الجلسة غير صالحة أو منتهية الصلاحية."));
    }

    /**
     * يلغي الجلسة (تسجيل الخروج أو إغلاق الاتصال).
     */
    public boolean invalidate(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return false;
        }
        return sessions.remove(sessionId) != null;
    }

    /**
     * يحذف الجلسات المنتهية من الذاكرة.
     */
    public int cleanupExpiredSessions() {
        Instant now = clock.instant();
        int removed = 0;
        for (var entry : sessions.entrySet()) {
            StoredSession session = entry.getValue();
            if (isExpired(session, now) && sessions.remove(entry.getKey(), session)) removed++;
        }
        return removed;
    }

    public void invalidateUser(long userId) {
        sessions.forEach((key, entry) -> {
            if (entry.context().userId() == userId) sessions.remove(key);
        });
    }

    public int activeSessionCount() {
        cleanupExpiredSessions();
        return sessions.size();
    }

    private boolean isExpired(StoredSession stored, Instant now) {
        Instant lifetimeExpiry = stored.context().createdAt().plus(maxLifetime);
        Instant idleExpiry = stored.lastAccessedAt().plus(idleTimeout);
        return !now.isBefore(lifetimeExpiry) || !now.isBefore(idleExpiry);
    }

    private String generateToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
