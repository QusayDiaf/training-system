package server.security;

import server.exception.UnauthorizedActionException;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.Objects;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * مدير الجلسات النشطة على السيرفر (Thread-Safe).
 * يربط كل رمز جلسة عشوائي بسياق المستخدم الموثّق في السيرفر.
 */
public final class SessionManager {

    private static final int TOKEN_BYTES = 32;

    private final ConcurrentHashMap<String, SessionContext> sessions = new ConcurrentHashMap<>();
    private final SecureRandom secureRandom = new SecureRandom();

    /**
     * ينشئ جلسة جديدة ويخزّنها ويعيد كائن SessionContext.
     */
    public SessionContext createSession(
            long userId,
            String email,
            SessionContext.Role role,
            Long studentId,
            Long instructorId
    ) {
        Objects.requireNonNull(role, "role مطلوب.");
        String token = generateToken();
        SessionContext context = new SessionContext(
                token,
                userId,
                email,
                role,
                studentId,
                instructorId,
                Instant.now()
        );
        sessions.put(token, context);
        return context;
    }

    /**
     * يجلب الجلسة إن كانت نشطة.
     */
    public Optional<SessionContext> findSession(String sessionId) {
        if (sessionId == null || sessionId.isBlank()) {
            return Optional.empty();
        }
        return Optional.ofNullable(sessions.get(sessionId));
    }

    /**
     * يجلب الجلسة النشطة أو يرمي UnauthorizedActionException.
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

    public int activeSessionCount() {
        return sessions.size();
    }

    private String generateToken() {
        byte[] bytes = new byte[TOKEN_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }
}
