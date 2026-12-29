package client.view;

import client.controller.AppException;
import client.controller.MockGateway;
import shared.dto.StudentRegistration;
import client.controller.TrainingGateway;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.*;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

import static client.controller.TrainingGateway.Role.*;
import static org.junit.jupiter.api.Assertions.*;

class ClientTest {
    private final MockGateway gateway = new MockGateway();

    private TrainingGateway.Account login(String name) throws AppException {
        gateway.logout();
        return gateway.login(name + "@test.ly", "1234");
    }

    private static java.util.List<Component> descendants(Container root) {
        var result = new java.util.ArrayList<Component>();
        for (var c : root.getComponents()) {
            result.add(c);
            if (c instanceof Container child) result.addAll(descendants(child));
        }
        return result;
    }

    private static void click(Container root,String text) {
        descendants(root).stream().filter(JButton.class::isInstance).map(JButton.class::cast)
                .filter(b -> text.equals(b.getText())).findFirst().orElseThrow().doClick(0);
    }

    @Test void adminCreatesBothProfilesWithoutLeavingTheDirectory() throws Exception {
        var admin = login("admin");
        SwingUtilities.invokeAndWait(() -> {
            var page = new AdminUsersView(new TestShell(),admin.id());
            page.reload();
            for (String role : new String[]{"طالب","مدرّب"}) {
                click(page,"تسجيل "+role);
                var form = find(page,RegisterView.class);
                var fields = descendants(form).stream().filter(JTextField.class::isInstance)
                        .map(JTextField.class::cast).toList();
                fields.get(0).setText("علي");
                fields.get(1).setText("حسن");
                fields.get(2).setText(role.equals("طالب") ? "learner@example.org" : "coach@example.org");
                fields.get(3).setText("passphrase");
                fields.get(4).setText("passphrase");
                click(form,"إنشاء حساب ال"+role);
                assertNull(find(page,RegisterView.class));
                var table = find(page,JTable.class);
                assertEquals(role,table.getValueAt(table.getSelectedRow(),2));
            }
        });
        gateway.logout();
        assertEquals(Set.of(TRAINER),gateway.login("coach@example.org","passphrase").roles());
        gateway.logout();
        assertEquals(Set.of(STUDENT),gateway.login("learner@example.org","passphrase").roles());
    }

    @Test void newStudentCanSignInAndEnrollButCannotManageUsers() throws Exception {
        var student = new StudentRegistration("  ندى ","حسن","  Nada@example.com  ");
        String password = "تجربة 12345";
        gateway.registerStudent(student,password.toCharArray());
        assertThrows(AppException.class, () -> gateway.login(student.email(),"1234"));
        assertThrows(AppException.class, () -> gateway.login(student.email(),"wrong-pass"));
        var account = gateway.login("NADA@example.com",password);
        assertEquals(Set.of(STUDENT),account.roles());
        assertEquals("ندى حسن",account.fullName());
        assertThrows(AppException.class,gateway::users);
        assertTrue(gateway.myEnrollments().isEmpty());
        assertEquals("ENROLLED",gateway.enroll(1));
        gateway.logout();
        assertThrows(AppException.class, () -> gateway.registerStudent(
                new StudentRegistration("علي","محمد","NADA@example.com"),"different".toCharArray()));
        assertEquals(account,gateway.login(student.email(),password));
        assertEquals(account.studentId(),gateway.myEnrollments().getFirst().studentId());
        login("admin");
        assertTrue(gateway.users().contains(account));
    }

    @Test void invalidRegistrationDoesNotCreateAnAccount() throws Exception {
        char[] secret = "passphrase".toCharArray();
        for (String email : new String[]{"admin@test.ly","missing-domain","x@.ly","two mails@example.ly"}) {
            var data = new StudentRegistration("ريم","علي",email);
            assertThrows(AppException.class, () -> gateway.registerStudent(data,secret));
        }
        var blankName = new StudentRegistration("   ","علي","reem@example.ly");
        assertThrows(AppException.class, () -> gateway.registerStudent(blankName,secret));
        var data = new StudentRegistration("ريم","علي","reem@example.ly");
        assertThrows(AppException.class, () -> gateway.registerStudent(data,"short".toCharArray()));
        assertThrows(AppException.class, () -> gateway.registerStudent(data,"ن".repeat(37).toCharArray()));
        login("admin");
        assertTrue(gateway.users().stream().noneMatch(u -> u.email().equals(data.email())));
    }

    @Test void credentialsAndProfiles() throws Exception {
        var user = login("noor");
        assertEquals(Set.of(STUDENT, TRAINER), user.roles());
        assertNotEquals(user.id(), user.instructorId());
        assertNotEquals(user.id(), user.studentId());
        assertEquals(2, ScheduleView.load(gateway, user, TRAINER).schedule().size());
        assertTrue(ScheduleView.load(gateway, user, STUDENT).schedule().isEmpty());
        assertThrows(AppException.class, () -> gateway.login(user.email(), "bad"));
        assertThrows(AppException.class, gateway::courses);
    }

    @Test void waitingOrderAndPromotion() throws Exception {
        var first = login("student");
        assertEquals("WAITLISTED", gateway.enroll(3));
        assertEquals("WAITLISTED", gateway.enroll(3));
        assertEquals(1, gateway.waitlistPosition(3));
        login("adam");
        gateway.enroll(3);
        assertEquals(2, gateway.waitlistPosition(3));
        login("admin");
        gateway.removeStudent(3, gateway.roster(3).getFirst().studentId());
        assertTrue(gateway.roster(3).stream().anyMatch(e ->
                e.studentId() == first.studentId() && e.status().equals("ENROLLED")));
        login("adam");
        assertEquals(1, gateway.waitlistPosition(3));
        gateway.cancel(3);
        assertEquals(0, gateway.waitlistPosition(3));
    }

    @Test void completionUnlocksPrerequisiteAndZeroIsAGrade() throws Exception {
        long student = login("student").studentId();
        assertThrows(AppException.class, () -> gateway.enroll(2));
        assertThrows(AppException.class, () -> gateway.enroll(4));
        assertEquals("ENROLLED", gateway.enroll(1));
        login("admin");
        assertThrows(AppException.class, () -> gateway.grade(1, student, 80));
        login("trainer");
        assertThrows(AppException.class, () -> gateway.roster(5));
        assertThrows(AppException.class, () -> gateway.grade(1, student, 88.125));
        gateway.grade(1, student, 0);
        gateway.complete(1, student);
        login("student");
        assertEquals("0", Labels.score(gateway.myEnrollments().getLast()));
        assertThrows(AppException.class, () -> gateway.cancel(1));
        assertEquals("ENROLLED", gateway.enroll(2));
    }

    @Test void courseEditsPreserveMultipleRequirementsAndRejectCycles() throws Exception {
        login("admin");
        var list = gateway.courses();
        gateway.saveCourse(list.get(1), Set.of(1L, 4L));
        assertEquals(Set.of(1L, 4L), Set.copyOf(gateway.prerequisites(2)));
        assertThrows(AppException.class, () -> gateway.saveCourse(list.getFirst(), Set.of(2L)));
        assertTrue(gateway.prerequisites(1).isEmpty());
        assertThrows(AppException.class, () -> gateway.changeRoles(3, Set.of(STUDENT)));
        gateway.changeRoles(4, Set.of(STUDENT, TRAINER));
        assertEquals(Set.of(STUDENT, TRAINER), login("ali").roles());
    }

    @Test void selectedCourseAndGradeStayTogether() throws Exception {
        var teacher = login("trainer");
        SwingUtilities.invokeAndWait(() -> {
            var page = new RosterView(new TestShell(), teacher.instructorId(), null);
            page.select(3);
            page.reload();
            JTable table = find(page, JTable.class);
            assertNotNull(table);
            assertEquals(1, table.getRowCount());
            assertEquals("علي خالد سالم", table.getValueAt(0, 0));
            page.select(1);
            page.reload();
            table.setRowSelectionInterval(1,1);
            assertEquals("88.25", find(page,JTextField.class).getText());
        });
    }

    @Test void rtlScrollingPagesUseTheViewportWidth() throws Exception {
        var student = login("student");
        SwingUtilities.invokeAndWait(() -> {
            var shell = new TestShell();
            for (var page : new Page[]{new DashboardView(shell,student,STUDENT), new CourseView(shell)}) {
                page.reload();
                page.applyComponentOrientation(ComponentOrientation.RIGHT_TO_LEFT);
                page.setSize(738,615);
                page.doLayout();
                var pane = find(page,JScrollPane.class);
                assertNotNull(pane);
                pane.setSize(650,425);
                pane.doLayout();
                pane.getViewport().doLayout();
                assertTrue(pane.getViewport().getView().getWidth() > 600);
            }
        });
    }

    private static <T> T find(Container container, Class<T> type) {
        for (var component : container.getComponents()) {
            if (type.isInstance(component)) return type.cast(component);
            if (component instanceof Container child) {
                T match = find(child, type);
                if (match != null) return match;
            }
        }
        return null;
    }

    private class TestShell implements Shell {
        public TrainingGateway gateway() { return gateway; }
        public void go(String page) { fail("Unexpected navigation to " + page); }
        public <T> void run(Callable<T> task, Consumer<T> success) {
            success.accept(assertDoesNotThrow(task::call));
        }
    }
}
