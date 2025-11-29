package ui;
import javax.swing.*; 
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener; // Import ActionListener for clarity

// Assuming 'ui' package contains StudentRegistration, Attendance, and ReportViewer
public class Dashboard {	
	// UI Styling
	private static final Color SIDEBAR_COLOR = new Color(44, 62, 80); // Dark Blue/Grey
	private static final Color BUTTON_COLOR = new Color(52, 152, 219); // Primary Blue
	private static final Color BACKGROUND_COLOR = new Color(245, 245, 245); 
	// Main method to start the application
	public static void main(String[] args) {
		SwingUtilities.invokeLater(() -> {
			new Dashboard().showDashboard();
		});
	}
	public void showDashboard() {
		JFrame frame = new JFrame("Attendance Dashboard");
		frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
		frame.setSize(900, 600);
		frame.setLocationRelativeTo(null);

		// Sidebar Panel Setup
		JPanel sidebar = new JPanel(new GridLayout(6, 1, 15, 15)); // Increased spacing
		sidebar.setPreferredSize(new Dimension(220, 0));
		sidebar.setBackground(SIDEBAR_COLOR);
		sidebar.setBorder(BorderFactory.createEmptyBorder(20, 20, 20, 20));

		// Buttons
		JButton registerBtn = createStyledButton("Register Student");
		JButton startBtn = createStyledButton("Start Attendance");
		JButton reportsBtn = createStyledButton("View Reports");
		JButton exportBtn = createStyledButton("Export Reports");
		
		// Empty placeholder to fill the grid
		sidebar.add(new JLabel("")); 
		
		// --- Action Listeners ---

		// 1. Register Student 
		registerBtn.addActionListener((ActionEvent e) -> {
			StudentRegistration rs = new StudentRegistration();
			rs.showRegisterDialog(frame);
		});
		// 2. Start Attendance (Starts camera directly using default index 0)
		startBtn.addActionListener((ActionEvent e) -> {
			Attendance attendance = new Attendance();
			attendance.startAttendance(frame); 
		});
		// 3. View Reports
		reportsBtn.addActionListener((ActionEvent e) -> {
			ReportViewer rv = new ReportViewer();
			rv.showReportViewer();
		});
		// 4. Export Reports (FIXED: Passing the 'frame' instance as the parent component)
		exportBtn.addActionListener((ActionEvent e) -> {
			// 'frame' is the JFrame created in this method, which is a Component.
			ReportExporter exporter = new ReportExporter(frame);
			exporter.exportReport(); 
		});

		// Add buttons to sidebar
		sidebar.add(registerBtn);
		sidebar.add(startBtn);
		sidebar.add(reportsBtn);
		sidebar.add(exportBtn);

		// Main Content Panel Setup
		JPanel mainPanel = new JPanel(new GridBagLayout()); // Use GridBagLayout for centering
		mainPanel.setBackground(BACKGROUND_COLOR);
		
		JLabel titleLabel = new JLabel("Face Recognition Attendance System");
		titleLabel.setFont(new Font("Segoe UI", Font.BOLD, 36));
		titleLabel.setForeground(SIDEBAR_COLOR);

		JLabel subtitleLabel = new JLabel("Use the sidebar menu for all operations.");
		subtitleLabel.setFont(new Font("Segoe UI", Font.PLAIN, 18));
		subtitleLabel.setForeground(Color.GRAY);

		JPanel headerPanel = new JPanel();
		headerPanel.setLayout(new BoxLayout(headerPanel, BoxLayout.Y_AXIS));
		headerPanel.setBackground(BACKGROUND_COLOR);
		titleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
		subtitleLabel.setAlignmentX(Component.CENTER_ALIGNMENT);
		headerPanel.add(titleLabel);
		headerPanel.add(Box.createRigidArea(new Dimension(0, 10)));
		headerPanel.add(subtitleLabel);

		mainPanel.add(headerPanel); // Add the header panel to the centered mainPanel

		frame.setLayout(new BorderLayout());
		frame.add(sidebar, BorderLayout.WEST);
		frame.add(mainPanel, BorderLayout.CENTER);
		frame.setVisible(true);
	}	
	// Helper method for consistent button styling
	private JButton createStyledButton(String text) {
		JButton button = new JButton(text);
		button.setBackground(BUTTON_COLOR);
		button.setForeground(Color.WHITE);
		button.setFont(new Font("Segoe UI", Font.BOLD, 16));
		button.setFocusPainted(false);
		button.setBorder(BorderFactory.createCompoundBorder(
			BorderFactory.createLineBorder(BUTTON_COLOR.darker(), 1),
			BorderFactory.createEmptyBorder(15, 10, 15, 10)
		));
		button.setHorizontalAlignment(SwingConstants.CENTER);
		return button;
	}
}
