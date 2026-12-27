package client.view;

import client.controller.TrainingGateway;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

/** ما تحتاجه الصفحة من التطبيق: الاتصال، والتنقل، والتنفيذ في الخلفية. */
public interface Shell {
    TrainingGateway gateway();
    void go(String page);
    <T> void run(Callable<T> task, Consumer<T> onSuccess);

    interface Action { void run() throws Exception; }

    default void act(Action action, Runnable after) {
        run(() -> { action.run(); return true; }, ok -> after.run());
    }
}
