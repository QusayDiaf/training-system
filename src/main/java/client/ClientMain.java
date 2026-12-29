package client;

import client.controller.AppController;
import client.network.ServerConnection;
import client.view.Ui;
import javax.swing.SwingUtilities;

public class ClientMain {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            Ui.install();
            new AppController(new ServerConnection()).start();
        });
    }
}