package server.service;

import at.favre.lib.crypto.bcrypt.BCrypt;
import server.dao.*;
import server.database.*;
import server.exception.*;
import server.security.*;
import shared.dto.*;
import shared.protocol.RoleChange;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;

public final class AccountService {
    private final UserDAO users;
    private final JdbcTransactionRunner transactions;
    private final SessionManager sessions;

    public AccountService(DatabaseConnection db, SessionManager sessions) {
        users = new UserDAO(db);
        transactions = new JdbcTransactionRunner(db);
        this.sessions = sessions;
    }

    public void registerStudent(StudentRegistration data, String password) {
        create(null,data,password,false);
    }

    public void createAccount(SessionContext actor, StudentRegistration data, String password, boolean trainer) {
        SessionContext.requireActive(actor);
        if (!actor.isAdmin()) throw new UnauthorizedActionException("Admin required");
        create(actor,data,password,trainer);
    }

    private void create(SessionContext actor, StudentRegistration data, String password, boolean trainer) {
        if (data == null || password == null) throw new AccountException("بيانات الحساب ناقصة.");
        char[] secret = password.toCharArray();
        try {
            String hash = hashPassword(data, secret);
            transactions.executeInTransaction(tx -> {
                if (actor != null) authorize(actor,tx);
                long id = users.create(tx,data,hash);
                if (trainer) users.addInstructor(tx,id);
                else users.addStudent(tx,id);
                return null;
            });
        } catch (DataAccessException failure) {
            if (failure.getCause() instanceof SQLException sql && sql.getErrorCode() == 1062)
                throw new AccountException("البريد الإلكتروني مستخدم. سجّل الدخول أو اختر بريداً آخر.");
            throw failure;
        } finally {
            Arrays.fill(secret,'\0');
        }
    }

    public static String hashPassword(StudentRegistration data, char[] password) {
        try { data.validate(password); }
        catch (IllegalArgumentException e) { throw new AccountException(e.getMessage()); }
        return BCrypt.withDefaults().hashToString(12,password);
    }

    private void authorize(SessionContext actor, EnrollmentService.TransactionContext tx) {
        SessionContext.requireActive(actor);
        if (!actor.isAdmin() || !users.isAdmin(tx,actor.userId()))
            throw new UnauthorizedActionException("Admin required");
    }

    public List<AccountDTO> directory(SessionContext actor) {
        return transactions.executeInTransaction(tx -> {
            authorize(actor,tx);
            var list = users.directory(tx);
            SessionContext.requireActive(actor);
            return list;
        });
    }

    public void changeRoles(SessionContext actor, RoleChange change) {
        SessionContext.requireActive(actor);
        if (change == null || change.userId() <= 0) throw new IllegalArgumentException();
        if (!actor.isAdmin() || actor.userId() == change.userId())
            throw new UnauthorizedActionException("Cannot modify this account");
        if (!change.student() && !change.instructor() && !change.admin())
            throw new AccountException("اختر صفة واحدة على الأقل.");
        try {
            transactions.executeInTransaction(tx -> {
                // Lock both identities in the same order even for simultaneous admin changes.
                long a = actor.userId(), b = change.userId();
                if (!users.lockUser(tx,Math.min(a,b)) || !users.lockUser(tx,Math.max(a,b)))
                    throw new ResourceNotFoundException("User", b);
                authorize(actor,tx);
                users.applyRoles(tx,change);
                SessionContext.requireActive(actor);
                return null;
            });
        } catch (DataAccessException failure) {
            if (failure.getCause() instanceof SQLException sql && sql.getErrorCode() == 1451)
                throw new AccountException("لا يمكن إزالة صفة مرتبطة بدورات أو تسجيلات أو طلبات انتظار.");
            throw failure;
        }
        sessions.invalidateUser(change.userId());
    }
}
