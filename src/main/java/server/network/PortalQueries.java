package server.network;

import server.dao.EnrollmentDAO;
import server.database.DatabaseConnection;
import server.database.JdbcTransactionRunner;
import server.exception.UnauthorizedActionException;
import server.security.SessionContext;
import shared.dto.EnrollmentDTO;
import java.util.List;

public final class PortalQueries {
    private final JdbcTransactionRunner transactions;
    private final EnrollmentDAO registrations = new EnrollmentDAO();

    PortalQueries(DatabaseConnection db) {
        transactions = new JdbcTransactionRunner(db);
    }

    List<EnrollmentDTO> mine(SessionContext actor) {
        SessionContext.requireActive(actor);
        long student = actor.requireStudentId();
        return transactions.executeInTransaction(tx -> {
            if (!registrations.isStudent(tx,student,actor.userId()))
                throw new UnauthorizedActionException("Student required");
            var rows = registrations.forStudent(tx,student);
            SessionContext.requireActive(actor);
            return rows;
        });
    }
}
