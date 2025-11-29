package ui;
import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
public class Login {
    private final String correctUser = "admin";
    private final String correctPass = "123";
    public void showLogin() {
        JFrame frame = new JFrame("Face Recognition Attendance - Login");
        frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        frame.setSize(350, 200);
        frame.setLocationRelativeTo(null);
        JPanel panel = new JPanel(new GridLayout(3,2,10,10));
        JLabel userLabel = new JLabel("Username:");
        JTextField userField = new JTextField();
        JLabel passLabel = new JLabel("Password:");
        JPasswordField passField = new JPasswordField();
        JButton loginBtn = new JButton("Login");
        loginBtn.addActionListener((ActionEvent e) -> {
            String u = userField.getText().trim();
            String p = new String(passField.getPassword()).trim();
            if(u.equals(correctUser) && p.equals(correctPass)) {
                frame.dispose();
                Dashboard d = new Dashboard();
                d.showDashboard();
            } else {
                JOptionPane.showMessageDialog(frame, "Invalid credentials", "Error", JOptionPane.ERROR_MESSAGE);
            }       });
        panel.add(userLabel); panel.add(userField);
        panel.add(passLabel); panel.add(passField);
        panel.add(new JLabel()); panel.add(loginBtn);
        frame.add(panel);
        frame.setVisible(true);  }
    public static void main(String[] args) {
        new Login().showLogin();
    }}
