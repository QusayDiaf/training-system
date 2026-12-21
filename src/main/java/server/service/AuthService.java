package server.service;

import server.entity.User;
import server.exception.ResourceNotFoundException;
import server.exception.UnauthorizedActionException;
import server.mapper.UserMapper;
import server.security.SessionContext;
import server.security.SessionManager;
import shared.dto.UserDTO;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;

/**
 * خدمة المصادقة وإدارة الجلسات على السيرفر.
 * تضمن عدم تمرير passwordHash أو كيان User الخام خارج حدود السيرفر.
 */
public class AuthService {

    /**
     * سجل حساب المصادقة كما يُحمّل من طبقة الـ DAO.
     */
    public record AuthAccount(
            User user,
            SessionContext.Role role,
            Long studentId,
            Long instructorId
    ) {
        public AuthAccount {
            Objects.requireNonNull(user, "user مطلوب.");
            Objects.requireNonNull(role, "role مطلوب.");
        }
    }

    /**
     * نتيجة تسجيل الدخول الآمنة لإرسالها إلى طبقة الشبكة.
     */
    public record LoginResult(
            SessionContext session,
            UserDTO user
    ) {}

    /**
     * عقد الربط مع طبقة الـ DAO (UserDAO / StudentDAO / InstructorDAO).
     */
    public interface AuthRepository {
        Optional<AuthAccount> findByEmail(String normalizedEmail);

        Optional<User> findUserById(long userId);
    }

    /**
     * عقد التحقق من كلمة المرور (يُربط بمكتبة BCrypt/Argon2 أو PBKDF2 لاحقاً).
     */
    @FunctionalInterface
    public interface PasswordVerifier {
        boolean matches(String rawPassword, String passwordHash);
    }

    private final AuthRepository authRepository;
    private final SessionManager sessionManager;
    private final PasswordVerifier passwordVerifier;

    public AuthService(
            AuthRepository authRepository,
            SessionManager sessionManager,
            PasswordVerifier passwordVerifier
    ) {
        this.authRepository = Objects.requireNonNull(authRepository, "authRepository مطلوب.");
        this.sessionManager = Objects.requireNonNull(sessionManager, "sessionManager مطلوب.");
        this.passwordVerifier = Objects.requireNonNull(passwordVerifier, "passwordVerifier مطلوب.");
    }

    /**
     * يوثّق المستخدم بالبريد الإلكتروني وكلمة المرور وينشئ جلسة موثّقة على السيرفر.
     */
    public LoginResult login(String email, String rawPassword) {
        if (email == null || email.isBlank() || rawPassword == null || rawPassword.isBlank()) {
            throw new UnauthorizedActionException("البريد الإلكتروني وكلمة المرور مطلوبان.");
        }

        String normalizedEmail = email.trim().toLowerCase(Locale.ROOT);
        AuthAccount account = authRepository.findByEmail(normalizedEmail)
                .orElseThrow(() -> new UnauthorizedActionException("بيانات الدخول غير صحيحة."));

        User user = account.user();
        if (user.getPasswordHash() == null || !passwordVerifier.matches(rawPassword, user.getPasswordHash())) {
            throw new UnauthorizedActionException("بيانات الدخول غير صحيحة.");
        }

        SessionContext session = sessionManager.createSession(
                user.getId(),
                user.getEmail(),
                account.role(),
                account.studentId(),
                account.instructorId()
        );

        return new LoginResult(session, UserMapper.toDTO(user));
    }

    /**
     * يلغي الجلسة الحالية عند تسجيل الخروج أو قطع الاتصال.
     */
    public void logout(String sessionId) {
        sessionManager.invalidate(sessionId);
    }

    /**
     * يتحقق من صلاحية الجلسة ويرجع سياق المستخدم الموثّق.
     */
    public SessionContext requireAuthenticated(String sessionId) {
        return sessionManager.requireSession(sessionId);
    }

    /**
     * يرجع بيانات المستخدم الحالي كـ UserDTO خالٍ من passwordHash.
     */
    public UserDTO getCurrentUser(String sessionId) {
        SessionContext session = requireAuthenticated(sessionId);
        User user = authRepository.findUserById(session.userId())
                .orElseThrow(() -> new ResourceNotFoundException("User", session.userId()));
        return UserMapper.toDTO(user);
    }
}
