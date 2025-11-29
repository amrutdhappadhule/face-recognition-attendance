
package ui;

import org.bytedeco.javacv.*;
import org.bytedeco.opencv.opencv_core.*;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;
import org.bytedeco.opencv.opencv_face.LBPHFaceRecognizer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.sql.*;
import java.time.LocalDateTime;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.HashMap;
import java.util.Map;
import org.bytedeco.javacpp.IntPointer;
import org.apache.logging.log4j.core.pattern.AbstractStyleNameConverter.White;
import org.bytedeco.javacpp.DoublePointer;

import static org.bytedeco.opencv.global.opencv_imgproc.cvtColor;
import static org.bytedeco.opencv.global.opencv_imgproc.COLOR_BGR2GRAY;
import static org.bytedeco.opencv.global.opencv_imgproc.putText;
import static org.bytedeco.opencv.global.opencv_imgproc.rectangle;
import static org.bytedeco.opencv.global.opencv_imgproc.FONT_HERSHEY_DUPLEX;
import static org.bytedeco.opencv.global.opencv_imgproc.resize;
import static org.bytedeco.opencv.global.opencv_core.cvRound;

public class Attendance {

    // Database and File Path Constants
    private static final String URL = "jdbc:mysql://localhost:3306/attendance_db";
    private static final String USER = "root";
    private static final String PASS = "6595";
    private static final String TRAINED_MODEL_PATH = "trained_model.yml";
    private static final String CASCADE_CLASSIFIER_PATH = "haarcascade_frontalface_default.xml";
    
    // UI Style Constants
    private static final Color PRIMARY_COLOR = new Color(52, 152, 219);
    private static final Color BACKGROUND_COLOR = new Color(44, 62, 80); 
    private static final Color ACCENT_COLOR = new Color(46, 204, 113);
    private static final Color DANGER_COLOR = new Color(231, 76, 60);

    // Frame and UI Components
    private JFrame cameraFrame;
    private JLabel cameraFeedLabel;
    private JLabel statusLabel;
    private ScheduledExecutorService feedExecutor; 

    // OpenCV Components
    private OpenCVFrameGrabber grabber = null;
    private OpenCVFrameConverter.ToMat converterToMat;
    private Java2DFrameConverter converterToBufferedImage;
    private CascadeClassifier faceDetector;
    private LBPHFaceRecognizer faceRecognizer;
    
    // Map to store student IDs and Names (Label -> Name)
    private Map<Integer, String> studentLabels = new HashMap<>();
    
    // Map to track marked attendance to prevent rapid re-marking
    private Map<Integer, Long> lastMarkedTime = new HashMap<>();
    private final long MARK_INTERVAL_MS = 5000; // 5 seconds interval

    public Attendance() {
        converterToMat = new OpenCVFrameConverter.ToMat();
        converterToBufferedImage = new Java2DFrameConverter();
        faceDetector = new CascadeClassifier(CASCADE_CLASSIFIER_PATH);
        faceRecognizer = LBPHFaceRecognizer.create();
    }

    /**
     * Starts the attendance capture process using the default camera (index 0).
     * @param parentFrame The parent JFrame for positioning.
     */
    public void startAttendance(JFrame parentFrame) {
        // 1. Load Model and Labels
        if (!loadModelAndLabels()) {
            JOptionPane.showMessageDialog(parentFrame, "Cannot start attendance. Model or student data failed to load.", "Error", JOptionPane.ERROR_MESSAGE);
            return;
        }

        // 2. Setup Camera UI
        cameraFrame = new JFrame("Attendance Capture");
        cameraFrame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        cameraFrame.setLayout(new BorderLayout());
        cameraFrame.setSize(800, 700); 
        cameraFrame.setLocationRelativeTo(parentFrame); 
        cameraFrame.getContentPane().setBackground(BACKGROUND_COLOR);

        JPanel feedPanel = new JPanel(new BorderLayout());
        feedPanel.setBorder(BorderFactory.createLineBorder(PRIMARY_COLOR, 3));
        feedPanel.setBackground(Color.BLACK);
        
        cameraFeedLabel = new JLabel("Starting Live Feed...", SwingConstants.CENTER);
        cameraFeedLabel.setForeground(Color.LIGHT_GRAY);
        cameraFeedLabel.setFont(new Font("Segoe UI", Font.PLAIN, 24));
        feedPanel.add(cameraFeedLabel, BorderLayout.CENTER);
        
        statusLabel = new JLabel("Waiting for camera initialization...", SwingConstants.CENTER);
        statusLabel.setForeground(ACCENT_COLOR);
        statusLabel.setFont(new Font("Segoe UI", Font.BOLD, 18));
        
        // --- CONTROL PANEL SETUP ---
        JPanel controlPanel = new JPanel(new BorderLayout(10, 0));
        controlPanel.setBorder(new EmptyBorder(10, 20, 10, 20));
        controlPanel.setBackground(BACKGROUND_COLOR);
        
        // Center the status label
        JPanel centerPanel = new JPanel();
        centerPanel.setBackground(BACKGROUND_COLOR);
        centerPanel.add(statusLabel);
        controlPanel.add(centerPanel, BorderLayout.CENTER);

        // Add Stop Button to the right (Addressing user's initial request)
        JButton stopButton = new JButton("Stop Camera");
        stopButton.setFont(new Font("Segoe UI", Font.BOLD, 14));
        stopButton.setBackground(DANGER_COLOR);
        stopButton.setForeground(Color.darkGray);
        stopButton.setFocusPainted(false);
        stopButton.addActionListener(e -> stopAttendance());
        
        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.setBackground(BACKGROUND_COLOR);
        buttonPanel.add(stopButton);
        controlPanel.add(buttonPanel, BorderLayout.EAST);
        // -------------------------

        cameraFrame.add(feedPanel, BorderLayout.CENTER);
        cameraFrame.add(controlPanel, BorderLayout.SOUTH);
        cameraFrame.setVisible(true);

        cameraFrame.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                stopAttendance();
            }
        });

        // 3. Start Camera Feed - Hardcoded to use the default camera (index 0)
        try {
            grabber = new OpenCVFrameGrabber(0); 
            
            grabber.start();
            feedExecutor = Executors.newSingleThreadScheduledExecutor();
            feedExecutor.scheduleAtFixedRate(this::processFrame, 0, 40, TimeUnit.MILLISECONDS); 
        } catch (FrameGrabber.Exception e) {
            JOptionPane.showMessageDialog(parentFrame, 
                "Error opening default camera (index 0). Check if the camera is connected and not in use by another application. Details: " + e.getMessage(), 
                "Camera Error", 
                JOptionPane.ERROR_MESSAGE);
            e.printStackTrace();
            // Dispose the camera window if initialization failed
            if(cameraFrame != null) cameraFrame.dispose();
        }
    }
    
    private boolean loadModelAndLabels() {
        // Load the trained model
        try {
            // Check if model file exists before reading
            if (!new java.io.File(TRAINED_MODEL_PATH).exists()) {
                System.err.println("Trained model file not found at: " + TRAINED_MODEL_PATH);
                JOptionPane.showMessageDialog(null, "Trained model file (trained_model.yml) not found. Please train the model first.", "Model Error", JOptionPane.ERROR_MESSAGE);
                return false;
            }
            faceRecognizer.read(TRAINED_MODEL_PATH);
            System.out.println("Trained model loaded successfully.");
        } catch (Exception e) {
            System.err.println("Could not load trained model: " + e.getMessage());
            return false;
        }

        // Load student labels from the database
        // NOTE: Ensure the MySQL JDBC driver is in your classpath (lib folder)
        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {
            String sql = "SELECT roll_no, name FROM students";
            Statement stmt = conn.createStatement();
            ResultSet rs = stmt.executeQuery(sql);
            
            while (rs.next()) {
                try {
                    // Use roll_no as the label identifier
                    int rollNo = Integer.parseInt(rs.getString("roll_no"));
                    String name = rs.getString("name");
                    studentLabels.put(rollNo, name);
                } catch (NumberFormatException e) {
                    System.err.println("Skipping student with non-numeric Roll No used as label: " + rs.getString("roll_no"));
                }
            }
            System.out.println("Loaded " + studentLabels.size() + " student labels.");
            return true;
        } catch (SQLException e) {
            System.err.println("Database error while loading student labels. Check connection details and ensure the 'students' table exists. Details: " + e.getMessage());
            e.printStackTrace();
            return false;
        }
    }

    private void processFrame() {
        String statusText = "Waiting for face detection...";
        
        try {
            org.bytedeco.javacv.Frame frame = grabber.grab();
            if (frame == null) {
                throw new FrameGrabber.Exception("Could not grab frame after successful start.");
            }
            
            Mat grabbedImage = converterToMat.convert(frame);
            if (grabbedImage.empty()) return;
            
            Mat grayImage = new Mat();
            // Convert the grabbed color image to grayscale
            cvtColor(grabbedImage, grayImage, COLOR_BGR2GRAY);

            RectVector faces = new RectVector();
            
            // Detect faces using the cascade classifier. The parameters (1.1, 5) are standard.
            faceDetector.detectMultiScale(grayImage, faces, 1.1, 5, 0, new Size(20, 20), new Size());
            
            statusLabel.setForeground(ACCENT_COLOR);

            for (int i = 0; i < faces.size(); i++) {
                Rect faceRect = faces.get(i);
                // Extract face region
                Mat face = new Mat(grayImage, faceRect);
                // Resize face to the required training size (160x160)
                resize(face, face, new Size(160, 160)); 
                
                IntPointer label = new IntPointer(1);
                DoublePointer confidence = new DoublePointer(1);
                
                faceRecognizer.predict(face, label, confidence);
                
                int predictedLabel = label.get(0);
                double confidenceValue = confidence.get(0);
                
                // --- ACCURACY FIX: TIGHTENING THE THRESHOLD ---
                // In LBPH, lower confidence is BETTER.
                // We are reducing the max acceptable confidence from 80.0 to 60.0 to reduce false positives.
                final double THRESHOLD = 60.0; 
                
                if (predictedLabel != -1 && confidenceValue < THRESHOLD && studentLabels.containsKey(predictedLabel)) {
                    String studentName = studentLabels.get(predictedLabel);
                    
                    // Draw a green rectangle and recognized name
                    rectangle(grabbedImage, faceRect, new Scalar(0, 255, 0, 0), 2, 8, 0);
                    putText(grabbedImage, studentName + " (" + cvRound(confidenceValue) + ")", 
                            new org.bytedeco.opencv.opencv_core.Point(faceRect.x(), faceRect.y() - 10), 
                            FONT_HERSHEY_DUPLEX, 1.0, new Scalar(0, 255, 0, 0));
                            
                    statusText = "Face Detected: " + studentName + " - Confidence: " + String.format("%.2f", confidenceValue);
                    
                    // Mark attendance (with cooldown check)
                    long currentTime = System.currentTimeMillis();
                    if (!lastMarkedTime.containsKey(predictedLabel) || (currentTime - lastMarkedTime.get(predictedLabel) > MARK_INTERVAL_MS)) {
                        markAttendanceInDB(String.valueOf(predictedLabel), studentName);
                        lastMarkedTime.put(predictedLabel, currentTime);
                    } else {
                        // Continuous status update for cooldown
                        statusText = studentName + " (Attendance Blocked - Cooldown)";
                        statusLabel.setForeground(Color.YELLOW);
                    }
                    
                } else {
                    // Draw a red rectangle for unknown/low-confidence faces
                    rectangle(grabbedImage, faceRect, new Scalar(0, 0, 255, 0), 2, 8, 0);
                    putText(grabbedImage, "Unknown (" + cvRound(confidenceValue) + ")", 
                            new org.bytedeco.opencv.opencv_core.Point(faceRect.x(), faceRect.y() - 10), 
                            FONT_HERSHEY_DUPLEX, 1.0, new Scalar(0, 0, 255, 0));
                    statusText = "Unknown Face Detected. Confidence: " + String.format("%.2f", confidenceValue);
                    statusLabel.setForeground(DANGER_COLOR);
                }
            }
            
            // If no faces are detected, keep the status neutral.
            if (faces.size() == 0) {
                 statusText = "No face detected in frame.";
            }

            final String finalStatusText = statusText;

            // Update UI on EDT
            SwingUtilities.invokeLater(() -> {
                statusLabel.setText(finalStatusText);
                BufferedImage bufferedImage = converterToBufferedImage.convert(converterToMat.convert(grabbedImage));
                if(bufferedImage != null) {
                    // Scale image to fit the label
                    Image scaledImage = bufferedImage.getScaledInstance(
                        cameraFeedLabel.getWidth() > 0 ? cameraFeedLabel.getWidth() : 600, 
                        cameraFeedLabel.getHeight() > 0 ? cameraFeedLabel.getHeight() : 400, 
                        Image.SCALE_SMOOTH);
                    cameraFeedLabel.setIcon(new ImageIcon(scaledImage));
                    cameraFeedLabel.setText("");
                }
            });

        } catch (FrameGrabber.Exception e) {
            System.err.println("Fatal Error processing frame: " + e.getMessage());
            SwingUtilities.invokeLater(() -> {
                statusLabel.setText("FATAL CAMERA ERROR: Shutting down feed.");
                statusLabel.setForeground(DANGER_COLOR);
            });
            stopAttendance();
        }
    }
    
    private void markAttendanceInDB(String rollNo, String studentName) {
        
        try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {
            // Check if attendance is already marked for today
            String checkSql = "SELECT COUNT(*) FROM attendance_records WHERE roll_no = ? AND DATE(mark_time) = CURDATE()";
            PreparedStatement checkStmt = conn.prepareStatement(checkSql);
            checkStmt.setString(1, rollNo);
            ResultSet rs = checkStmt.executeQuery();
            rs.next();
            
            if (rs.getInt(1) > 0) {
                System.out.println("Attendance already marked for " + studentName + " today.");
                // Update status label to show that attendance is already done
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText(studentName + ": Attendance already marked for today.");
                    statusLabel.setForeground(ACCENT_COLOR); // Green/Success color
                });
                return; // Already marked for today, skip insertion
            }
            
            // Insert new attendance record
            String insertSql = "INSERT INTO attendance_records (roll_no, student_name, mark_time) VALUES (?, ?, ?)";
            PreparedStatement insertStmt = conn.prepareStatement(insertSql);
            insertStmt.setString(1, rollNo); 
            insertStmt.setString(2, studentName);
            // Use current timestamp
            insertStmt.setTimestamp(3, Timestamp.valueOf(LocalDateTime.now())); 
            
            int rowsAffected = insertStmt.executeUpdate();
            
            if (rowsAffected > 0) {
                System.out.println("Attendance marked for: " + studentName + " (" + rollNo + ") [DB Saved]");
                SwingUtilities.invokeLater(() -> {
                    statusLabel.setText("ATTENDANCE MARKED for " + studentName + "! (Saved)");
                    statusLabel.setForeground(Color.GREEN);
                });
            }

        } catch (SQLException ex) {
            System.err.println("Database Error during attendance marking: " + ex.getMessage());
            ex.printStackTrace();
            SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(cameraFrame, "Database Error during attendance marking: " + ex.getMessage(), "DB Error", JOptionPane.ERROR_MESSAGE));
        }
    }

    public void stopAttendance() {
        if (feedExecutor != null) {
            feedExecutor.shutdownNow();
        }
        if (grabber != null) {
            try {
                grabber.stop();
                grabber.release();
                System.out.println("Camera feed stopped and released.");
            } catch (FrameGrabber.Exception e) {
                e.printStackTrace();
            }
        }
        if (cameraFrame != null) {
            // Ensure disposal happens on the EDT 
            SwingUtilities.invokeLater(() -> {
                if (cameraFrame != null) {
                    cameraFrame.dispose();
                    cameraFrame = null; // Clear reference after disposal
                }
            });
        }
    }
}
