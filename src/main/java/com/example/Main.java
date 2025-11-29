package com.example;

import ui.Login;

import javax.swing.SwingUtilities;
                                
public class Main {
    public static void main(String[] args) {
        // Launch the login UI on the Event Dispatch Thread
        SwingUtilities.invokeLater(() -> {
            Login login = new Login();
            login.showLogin();
        });
    }
}
