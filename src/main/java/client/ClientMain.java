package client;

import client.controller.AppController;
import client.controller.MockGateway;
import javax.swing.SwingUtilities;

public class ClientMain {
    public static void main(String[] args) {
        // عند جاهزية الشبكة: استبدل MockGateway بـ ServerConnection
        SwingUtilities.invokeLater(() -> new AppController(new MockGateway()).start());
    }
}
