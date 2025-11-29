
package ui;

import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.Statement;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Vector;

import javax.swing.*;
import javax.swing.table.DefaultTableModel;

import db.DatabaseConnection;

/**
 * ReportViewer class handles the display of attendance reports.
 * It shows today's attendance by default and allows viewing all history.
 */
public class ReportViewer extends JFrame {

    private JTable reportTable;
    private DefaultTableModel tableModel;
    private JButton viewAllButton;
    private JButton viewTodayButton;

    // Database connection details are managed by DatabaseConnection class
    private static final String ATTENDANCE_TABLE = "attendance_records";
    // CRITICAL FIX: The actual table name in the database is 'students'
    private static final String STUDENT_TABLE = "students";
    private static final String ATTENDANCE_SQL_FORMAT = "yyyy-MM-dd";
    
    /**
     * Constructor sets up the main window and UI components.
     */
    public ReportViewer() {
        setTitle("Attendance Reports");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE); // Close only this window
        setSize(800, 600);
        setLocationRelativeTo(null); // Center the window

        // Set up the main layout
        setLayout(new BorderLayout());

        // Header Panel
        JLabel headerLabel = new JLabel("Daily Attendance Records", SwingConstants.CENTER);
        headerLabel.setFont(new Font("Segoe UI", Font.BOLD, 24));
        headerLabel.setBorder(BorderFactory.createEmptyBorder(20, 0, 20, 0));
        add(headerLabel, BorderLayout.NORTH);

        // Table Panel (Center)
        setupTable();
        JScrollPane scrollPane = new JScrollPane(reportTable);
        add(scrollPane, BorderLayout.CENTER);

        // Control Panel (South)
        JPanel controlPanel = new JPanel();
        controlPanel.setLayout(new FlowLayout(FlowLayout.CENTER, 20, 10));
        
        // Button to switch to viewing all records
        viewAllButton = new JButton("View All Attendance History");
        viewAllButton.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        viewAllButton.addActionListener(e -> loadReportData(false)); // Load all data
        controlPanel.add(viewAllButton);
        
        // Button to switch back to viewing today's records
        viewTodayButton = new JButton("View Today's Report");
        viewTodayButton.setFont(new Font("Segoe UI", Font.PLAIN, 16));
        viewTodayButton.addActionListener(e -> loadReportData(true)); // Load today's data
        viewTodayButton.setEnabled(false); // Today's report is default, so disable initially
        controlPanel.add(viewTodayButton);
        
        add(controlPanel, BorderLayout.SOUTH);

        // Load today's data by default when the viewer opens
        loadReportData(true); 
    }

    /**
     * Sets up the structure of the JTable and its model.
     */
    private void setupTable() {
        // Define column names
        Vector<String> columnNames = new Vector<>();
        columnNames.add("ID");
        columnNames.add("Roll Number");
        columnNames.add("Student Name");
        columnNames.add("Time Marked"); // Updated label to match database column name 'mark_time'

        // Initialize table model
        tableModel = new DefaultTableModel(columnNames, 0) {
            @Override
            public boolean isCellEditable(int row, int column) {
                return false; // All cells uneditable
            }
        };

        // Initialize JTable with the model
        reportTable = new JTable(tableModel);
        reportTable.setFont(new Font("Segoe UI", Font.PLAIN, 14));
        reportTable.setRowHeight(25);
        reportTable.getTableHeader().setFont(new Font("Segoe UI", Font.BOLD, 14));
        reportTable.getTableHeader().setReorderingAllowed(false);
    }

    /**
     * Loads attendance data from the database.
     * @param todayOnly If true, loads only today's records. If false, loads all history.
     */
    private void loadReportData(boolean todayOnly) {
        // Clear existing data
        tableModel.setRowCount(0);

        Connection conn = null;
        PreparedStatement pstmt = null;
        ResultSet rs = null;

        try {
            conn = DatabaseConnection.getConnection();
            String sql;
            
            // CRITICAL FIX: Use sd.name (actual column in students table) and alias it as student_name
            // to match the rs.getString("student_name") call below (Line 493).
            String selectClause = "SELECT ar.id, sd.roll_no, sd.name AS student_name, ar.mark_time ";
            String fromClause = "FROM " + ATTENDANCE_TABLE + " ar ";
            String joinClause = "JOIN " + STUDENT_TABLE + " sd ON ar.roll_no = sd.roll_no ";
            String orderByClause = "ORDER BY ar.mark_time DESC";

            if (todayOnly) {
                // Get today's date formatted for SQL
                String todayDate = LocalDate.now().format(DateTimeFormatter.ofPattern(ATTENDANCE_SQL_FORMAT));
                
                // Query for today's records
                sql = selectClause + fromClause + joinClause + 
                      "WHERE DATE(ar.mark_time) = ? " + orderByClause;
                
                pstmt = conn.prepareStatement(sql);
                pstmt.setString(1, todayDate);
                
            } else {
                // Query for all history
                sql = selectClause + fromClause + joinClause + orderByClause;
                pstmt = conn.prepareStatement(sql);
            }

            rs = pstmt.executeQuery();

            int counter = 1;
            while (rs.next()) {
                Vector<Object> row = new Vector<>();
                row.add(counter++); // S.No.
                // Fetching the correct columns confirmed from the database schema:
                row.add(rs.getString("roll_no"));
                // Fetching via the alias "student_name" set in the SELECT clause:
                row.add(rs.getString("student_name"));
                row.add(rs.getTimestamp("mark_time").toString()); // Get full timestamp
                tableModel.addRow(row);
            }
            
            // Update button states
            viewTodayButton.setEnabled(!todayOnly);
            viewAllButton.setEnabled(todayOnly);

        } catch (Exception e) {
            JOptionPane.showMessageDialog(this, "Error loading report data: " + e.getMessage(), 
                                         "Database Error", JOptionPane.ERROR_MESSAGE);
            e.printStackTrace();
        } finally {
            DatabaseConnection.closeResources(rs, pstmt, conn);
        }
    }

    /**
     * Shows the ReportViewer window.
     */
    public void showReportViewer() {
        setVisible(true);
    }
}
