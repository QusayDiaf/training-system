package client.network;

import client.controller.AppController;
import client.controller.TrainingGateway.Account;
import javax.swing.*;
import java.util.List;
import java.util.concurrent.FutureTask;

/** Launch the team's unchanged Swing UI with the real gateway. */
public final class NetworkClientMain {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() ->
                new AppController(new ServerConnection(5000, NetworkClientMain::select)).start());
    }

    private static int select(List<Account> roles) {
        String[] labels = roles.stream().map(a -> switch (a.role()) {
            case ADMIN -> "مشرف";
            case TRAINER -> "مدرّب";
            case STUDENT -> "طالب";
        }).toArray(String[]::new);
        var dialog = new FutureTask<Integer>(() -> JOptionPane.showOptionDialog(null,
                "اختر صفة الدخول", "الدخول", JOptionPane.DEFAULT_OPTION,
                JOptionPane.QUESTION_MESSAGE,null,labels,labels[0]));
        if (SwingUtilities.isEventDispatchThread()) dialog.run();
        else SwingUtilities.invokeLater(dialog);
        try { return dialog.get(); }
        catch (InterruptedException e) { Thread.currentThread().interrupt(); return -1; }
        catch (java.util.concurrent.ExecutionException e) { throw new IllegalStateException(e); }
    }
}
