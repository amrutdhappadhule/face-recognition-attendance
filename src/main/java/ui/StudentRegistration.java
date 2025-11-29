
package ui;

import org.bytedeco.javacv.Frame;
import org.bytedeco.javacv.FrameGrabber;
import org.bytedeco.javacv.OpenCVFrameConverter;
import org.bytedeco.javacv.OpenCVFrameGrabber;
import org.bytedeco.javacv.Java2DFrameConverter;
import org.bytedeco.opencv.opencv_core.Mat;
import org.bytedeco.opencv.opencv_core.Rect;
import org.bytedeco.opencv.opencv_objdetect.CascadeClassifier;
import org.bytedeco.opencv.opencv_face.LBPHFaceRecognizer;
import org.bytedeco.opencv.opencv_core.MatVector;
import org.bytedeco.opencv.opencv_core.RectVector;
import org.bytedeco.opencv.opencv_core.Size;
import org.bytedeco.javacpp.IntPointer;
import java.nio.IntBuffer;
import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.File;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.ArrayList;
import java.util.List;

import static org.bytedeco.opencv.global.opencv_core.*;
import static org.bytedeco.opencv.global.opencv_imgcodecs.imread;
import static org.bytedeco.opencv.global.opencv_imgcodecs.imwrite;
import static org.bytedeco.opencv.global.opencv_imgcodecs.IMREAD_GRAYSCALE;
import static org.bytedeco.opencv.global.opencv_imgproc.cvtColor;
import static org.bytedeco.opencv.global.opencv_imgproc.COLOR_BGR2GRAY;
import static org.bytedeco.opencv.global.opencv_imgproc.resize;


public class StudentRegistration {

	private static final String URL = "jdbc:mysql://localhost:3306/attendance_db";
	private static final String USER = "root";
	private static final String PASS = "6595";
	private static final String DATASET_PATH = "dataset/";
	private static final String TRAINED_MODEL_PATH = "trained_model.yml";
	private static final String CASCADE_CLASSIFIER_PATH = "haarcascade_frontalface_default.xml";
	private static final int NUM_IMAGES_TO_CAPTURE = 20;
	private static final int CAPTURE_RATE_MS = 500; 
	
	// UI Style Constants
	private static final Color PRIMARY_COLOR = new Color(52, 152, 219); // Blue
	private static final Color BACKGROUND_COLOR = new Color(44, 62, 80); // Dark Blue/Grey
	private static final Color ACCENT_COLOR = new Color(46, 204, 113); // Green

	private JTextField rollNoField;
	private JTextField nameField;
	private JFrame mainFrame;
	private JFrame cameraFrame;

	private OpenCVFrameGrabber grabber = null;
	private OpenCVFrameConverter.ToMat converterToMat;
	private Java2DFrameConverter converterToBufferedImage;
	private CascadeClassifier faceDetector;
	private JLabel cameraFeedLabel;
	
	private ScheduledExecutorService feedExecutor; 
	private ScheduledExecutorService burstExecutor; 

	private int imagesCaptured = 0;
	private String currentRollNo;
	private JButton captureButton; 
	private JLabel statusLabel;

	public StudentRegistration() {
		// Set the system's look and feel for a more modern appearance
		try {
			UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
		} catch (Exception e) {
			System.err.println("Could not set System Look and Feel.");
		}
		converterToMat = new OpenCVFrameConverter.ToMat();
		converterToBufferedImage = new Java2DFrameConverter();
		faceDetector = new CascadeClassifier(CASCADE_CLASSIFIER_PATH);
	}
	
	public void showRegisterDialog(JFrame parentFrame) {
		this.mainFrame = parentFrame;
		JDialog dialog = new JDialog(parentFrame, "Register Student", true);
		
		// --- Dialog Styling ---
		dialog.getContentPane().setBackground(BACKGROUND_COLOR);
		dialog.setLayout(new GridBagLayout());
		dialog.setSize(350, 200);
		dialog.setLocationRelativeTo(parentFrame);

		GridBagConstraints gbc = new GridBagConstraints();
		gbc.insets = new Insets(8, 8, 8, 8);
		gbc.fill = GridBagConstraints.HORIZONTAL;

		// Roll No Label
		JLabel rollNoLabel = new JLabel("Roll No:");
		rollNoLabel.setForeground(Color.WHITE);
		rollNoLabel.setFont(new Font("Segoe UI", Font.BOLD, 14));
		gbc.gridx = 0;
		gbc.gridy = 0;
		dialog.add(rollNoLabel, gbc);

		// Roll No Field
		rollNoField = new JTextField(15);
		rollNoField.setPreferredSize(new Dimension(200, 30));
		gbc.gridx = 1;
		gbc.gridy = 0;
		dialog.add(rollNoField, gbc);

		// Name Label
		JLabel nameLabel = new JLabel("Name:");
		nameLabel.setForeground(Color.WHITE);
		nameLabel.setFont(new Font("Segoe UI", Font.BOLD, 14));
		gbc.gridx = 0;
		gbc.gridy = 1;
		dialog.add(nameLabel, gbc);

		// Name Field
		nameField = new JTextField(15);
		nameField.setPreferredSize(new Dimension(200, 30));
		gbc.gridx = 1;
		gbc.gridy = 1;
		dialog.add(nameField, gbc);

		// Register Button
		JButton registerButton = new JButton("Register & Continue to Camera");
		registerButton.setBackground(PRIMARY_COLOR);
		registerButton.setForeground(Color.darkGray);
		registerButton.setFont(new Font("Segoe UI", Font.BOLD, 14));
		registerButton.setFocusPainted(false);
		registerButton.setBorder(BorderFactory.createEmptyBorder(10, 20, 10, 20));
		
		gbc.gridx = 0;
		gbc.gridy = 2;
		gbc.gridwidth = 2; // Span across two columns
		gbc.insets = new Insets(20, 8, 8, 8); // Add top padding
		dialog.add(registerButton, gbc);

		registerButton.addActionListener(e -> {
			String rollNo = rollNoField.getText();
			String name = nameField.getText();

			if (rollNo.isEmpty() || name.isEmpty()) {
				JOptionPane.showMessageDialog(dialog, "Please fill in all fields.", "Error", JOptionPane.ERROR_MESSAGE);
				return;
			}
            
            // --- START: MODIFIED LOGIC FOR DUPLICATE CHECK ---
			try (Connection conn = DriverManager.getConnection(URL, USER, PASS)) {
				// Changed the SQL to a simple INSERT. 
				// This relies on 'roll_no' being a PRIMARY KEY or UNIQUE index in the DB.
				String sql = "INSERT INTO students (roll_no, name) VALUES (?, ?)";
				PreparedStatement stmt = conn.prepareStatement(sql);
				
				stmt.setString(1, rollNo); 
				stmt.setString(2, name);
				stmt.executeUpdate();
				
				// Only proceed if insertion was successful
				dialog.dispose();
				this.currentRollNo = rollNo;
				startCameraFeed(); 

			} catch (SQLException ex) {
                // MySQL Error Code 1062 is typically for Duplicate entry for key 'PRIMARY' or 'UNIQUE'
                if (ex.getErrorCode() == 1062) {
                    JOptionPane.showMessageDialog(dialog, 
                        "Error: Roll No. " + rollNo + " already exists in the database. Please use a unique Roll No.", 
                        "Duplicate Roll Number Detected", 
                        JOptionPane.WARNING_MESSAGE);
                } else {
                    JOptionPane.showMessageDialog(dialog, "Database Error: " + ex.getMessage(), "Error", JOptionPane.ERROR_MESSAGE);
                    ex.printStackTrace();
                }
			}
            // --- END: MODIFIED LOGIC FOR DUPLICATE CHECK ---
		});

		dialog.setVisible(true);
	}

	private void startCameraFeed() {
		imagesCaptured = 0; 
		
		cameraFrame = new JFrame("Face Capture: " + currentRollNo + " (" + nameField.getText() + ")");
		cameraFrame.setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
		cameraFrame.setLayout(new BorderLayout());
		cameraFrame.setSize(700, 650); 
		cameraFrame.setLocationRelativeTo(null);
		cameraFrame.getContentPane().setBackground(BACKGROUND_COLOR); // Frame background

		// --- Camera Feed Panel ---
		JPanel feedPanel = new JPanel(new BorderLayout());
		feedPanel.setBorder(BorderFactory.createLineBorder(PRIMARY_COLOR, 3));
		feedPanel.setBackground(Color.BLACK);
		
		cameraFeedLabel = new JLabel("Initializing Camera...", SwingConstants.CENTER);
		cameraFeedLabel.setForeground(Color.LIGHT_GRAY);
		cameraFeedLabel.setFont(new Font("Segoe UI", Font.PLAIN, 18));
		feedPanel.add(cameraFeedLabel, BorderLayout.CENTER);
		
		cameraFrame.add(feedPanel, BorderLayout.CENTER);
		
		// --- Control Panel ---
		JPanel controlPanel = new JPanel(new BorderLayout(10, 10));
		controlPanel.setBorder(new EmptyBorder(10, 20, 10, 20));
		controlPanel.setBackground(BACKGROUND_COLOR);
		
		// Status Label
		statusLabel = new JLabel("Ready to Capture 20 Photos. Keep your face centered.", SwingConstants.CENTER);
		statusLabel.setForeground(ACCENT_COLOR);
		statusLabel.setFont(new Font("Segoe UI", Font.BOLD, 16));
		controlPanel.add(statusLabel, BorderLayout.NORTH);
		
		// Button Panel
		JPanel buttonPanel = new JPanel();
		buttonPanel.setBackground(BACKGROUND_COLOR);
		
		captureButton = new JButton("Start 20-Photo Burst Capture");
		captureButton.setBackground(ACCENT_COLOR);
		captureButton.setForeground(Color.BLACK);
		captureButton.setFont(new Font("Segoe UI", Font.BOLD, 16));
		captureButton.setFocusPainted(false);
		captureButton.setBorder(BorderFactory.createEmptyBorder(12, 25, 12, 25));
		
		captureButton.addActionListener(e -> startBurstCapture()); 
		buttonPanel.add(captureButton);
		
		controlPanel.add(buttonPanel, BorderLayout.CENTER);
		cameraFrame.add(controlPanel, BorderLayout.SOUTH);
		
		cameraFrame.setVisible(true);

		cameraFrame.addWindowListener(new WindowAdapter() {
			@Override
			public void windowClosing(WindowEvent e) {
				stopCapture();
			}
		});

		try {
			grabber = new OpenCVFrameGrabber(0);
			grabber.start();
			feedExecutor = Executors.newSingleThreadScheduledExecutor();
			feedExecutor.scheduleAtFixedRate(this::processFrame, 0, 50, TimeUnit.MILLISECONDS); 
		} catch (FrameGrabber.Exception e) {
			JOptionPane.showMessageDialog(mainFrame, "Error opening camera.", "Camera Error", JOptionPane.ERROR_MESSAGE);
			e.printStackTrace();
			if(cameraFrame != null) cameraFrame.dispose();
		}
	}

	private void processFrame() {
		try {
			Frame frame = grabber.grab();
			if (frame != null) {
				BufferedImage bufferedImage = converterToBufferedImage.convert(frame);
				if(bufferedImage != null) {
					cameraFeedLabel.setIcon(new ImageIcon(bufferedImage));
					cameraFeedLabel.setText("");
				}
			}
		} catch (FrameGrabber.Exception e) {
			System.err.println("Error processing frame: " + e.getMessage());
			if (feedExecutor != null && !feedExecutor.isShutdown()) {
					stopCapture();
			}
		}
	}

	private void startBurstCapture() {
		if (burstExecutor != null && !burstExecutor.isTerminated()) {
			JOptionPane.showMessageDialog(cameraFrame, "Capture is already in progress.", "Warning", JOptionPane.WARNING_MESSAGE);
			return;
		}

		// Disable button during burst
		captureButton.setEnabled(false);
		statusLabel.setText("Capturing... 0/" + NUM_IMAGES_TO_CAPTURE + " (Please remain still)");
		
		// Create the necessary dataset directory if it doesn't exist
		File datasetDir = new File(DATASET_PATH);
		if (!datasetDir.exists()) {
			datasetDir.mkdirs();
		}
		
		burstExecutor = Executors.newSingleThreadScheduledExecutor();
		burstExecutor.scheduleAtFixedRate(this::takePhotoAndSave, 0, CAPTURE_RATE_MS, TimeUnit.MILLISECONDS);
	}

	private void takePhotoAndSave() {
		if (imagesCaptured >= NUM_IMAGES_TO_CAPTURE) {
			if (burstExecutor != null) {
				burstExecutor.shutdownNow();
			}
			
			// Final actions on the Event Dispatch Thread (EDT)
			SwingUtilities.invokeLater(() -> {
				statusLabel.setText("Capture Complete! Training Model...");
				// Re-enable button just in case of future use, though we dispose the frame next
				captureButton.setEnabled(true); 
				stopCapture();
				trainAndSaveModel();
				JOptionPane.showMessageDialog(mainFrame, 
					"Student " + currentRollNo + " registered and model trained successfully!", 
					"Registration Complete", JOptionPane.INFORMATION_MESSAGE);
			});
			return;
		}

		try {
			Frame frame = grabber.grab();
			Mat grabbedImage = converterToMat.convert(frame);
			
			if (grabbedImage != null && !grabbedImage.empty()) {
				Mat grayImage = new Mat();
				cvtColor(grabbedImage, grayImage, COLOR_BGR2GRAY);

				RectVector faces = new RectVector();
				faceDetector.detectMultiScale(grayImage, faces);

				if (faces.size() > 0) {
					Rect faceRect = faces.get(0);
					Mat face = new Mat(grayImage, faceRect);
					resize(face, face, new Size(160, 160));
					
					String filePath = DATASET_PATH + currentRollNo + "_" + imagesCaptured + ".png";
					imwrite(filePath, face);
					
					imagesCaptured++;
					
					// Update status label on the EDT
					SwingUtilities.invokeLater(() -> {
						statusLabel.setText("Capturing... " + imagesCaptured + "/" + NUM_IMAGES_TO_CAPTURE);
					});
					
					System.out.println("Captured image " + imagesCaptured + "/" + NUM_IMAGES_TO_CAPTURE);
				} else {
					// Show warning without incrementing imagesCaptured
					SwingUtilities.invokeLater(() -> {
						statusLabel.setText("!!! Face NOT Detected. Please center your face. ( " + imagesCaptured + "/" + NUM_IMAGES_TO_CAPTURE + " ) !!!");
					});
				}
			}
		} catch (FrameGrabber.Exception e) {
			System.err.println("Error capturing frame: " + e.getMessage());
			if (burstExecutor != null) burstExecutor.shutdownNow();
			stopCapture();
		}
	}


	private void stopCapture() {
		if (feedExecutor != null) {
			feedExecutor.shutdownNow();
		}
		if (burstExecutor != null) {
			burstExecutor.shutdownNow();
		}
		if (grabber != null) {
			try {
				grabber.stop();
				grabber.release();
			} catch (FrameGrabber.Exception e) {
				e.printStackTrace();
			}
		}
		if (cameraFrame != null) {
			cameraFrame.dispose();
		}
	}
	
	private void trainAndSaveModel() {
		File root = new File(DATASET_PATH);
		File[] imageFiles = root.listFiles();

		if (imageFiles == null || imagesCaptured <= 0) {
			System.err.println("No images found in the 'dataset' folder. Please check permissions or captured images count.");
			return;
		}

		List<Mat> images = new ArrayList<>();
		List<Integer> labels = new ArrayList<>();

		for (File imageFile : imageFiles) {
			if (!imageFile.getName().endsWith(".png")) continue;
			try {
				// Ensure Roll_No is parsed as an Integer for the label
				// Safely extract the roll number, handling possible non-numeric IDs better
				String fileName = imageFile.getName();
				String rollNoStr = fileName.split("_")[0];
				int label = Integer.parseInt(rollNoStr); 

				Mat img = imread(imageFile.getAbsolutePath(), IMREAD_GRAYSCALE);
				if (img.empty()) {
					System.err.println("Could not read image: " + imageFile.getName());
					continue;
				}
				images.add(img);
				labels.add(label);
			} catch (NumberFormatException e) {
				System.err.println("Skipping file with invalid numeric roll number: " + imageFile.getName());
			}
		}

		if (images.isEmpty()) {
			System.err.println("No valid images to train the model.");
			return;
		}
		
		MatVector imageMatVector = new MatVector(images.size());
		IntBuffer labelBuffer = IntBuffer.allocate(labels.size());

		for (int i = 0; i < images.size(); i++) {
			imageMatVector.put(i, images.get(i));
			labelBuffer.put(labels.get(i));
		}
		labelBuffer.rewind();
		
		LBPHFaceRecognizer faceRecognizer = LBPHFaceRecognizer.create();
		
		try {
			Mat labelMat = new Mat(labels.size(), 1, CV_32SC1, new IntPointer(labelBuffer));
			
			faceRecognizer.train(imageMatVector, labelMat);
			faceRecognizer.save(TRAINED_MODEL_PATH);
			System.out.println("Model trained and saved successfully at: " + TRAINED_MODEL_PATH);
		} catch (Exception e) {
			System.err.println("Error during model training or saving: " + e.getMessage());
			e.printStackTrace();
		}
	}
}
