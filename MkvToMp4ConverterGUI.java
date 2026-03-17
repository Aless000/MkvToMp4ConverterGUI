import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class MkvToMp4ConverterGUI extends JFrame {
    private JTextField inputField;
    private JTextField outputField;
    private JComboBox<String> audioTrackCombo;
    private JComboBox<String> subtitleTrackCombo;
    private JTextArea outputArea;
    private File inputFile;
    private List<String> audioTracks;
    private List<String> subtitleTracks;

    public MkvToMp4ConverterGUI() {
        // Setup main window properties
        setTitle("MKV to MP4 Converter with Audio and Hardsub Selection");
        setSize(850, 450); 
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        // Initialize GUI components
        JPanel inputPanel = new JPanel(new GridLayout(5, 1));

        JPanel filePanel = new JPanel(new FlowLayout());
        inputField = new JTextField(40);
        JButton browseButton = new JButton("Browse");
        filePanel.add(new JLabel("Input File:"));
        filePanel.add(inputField);
        filePanel.add(browseButton);
        inputPanel.add(filePanel);

        JPanel outputPanel = new JPanel(new FlowLayout());
        outputField = new JTextField(40);
        JButton outputBrowseButton = new JButton("Save As");
        outputPanel.add(new JLabel("Output File:"));
        outputPanel.add(outputField);
        outputPanel.add(outputBrowseButton);
        inputPanel.add(outputPanel);

        JPanel audioPanel = new JPanel(new FlowLayout());
        audioTrackCombo = new JComboBox<>();
        audioPanel.add(new JLabel("Audio Track:"));
        audioPanel.add(audioTrackCombo);
        inputPanel.add(audioPanel);

        JPanel subtitlePanel = new JPanel(new FlowLayout());
        subtitleTrackCombo = new JComboBox<>();
        subtitlePanel.add(new JLabel("Subtitle Track (hardsub):"));
        subtitlePanel.add(subtitleTrackCombo);
        inputPanel.add(subtitlePanel);

        JButton convertButton = new JButton("Convert");
        inputPanel.add(convertButton);

        outputArea = new JTextArea();
        outputArea.setEditable(false);
        JScrollPane scrollPane = new JScrollPane(outputArea);

        add(inputPanel, BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);

        // Action listeners
        browseButton.addActionListener(e -> chooseInputFile());
        outputBrowseButton.addActionListener(e -> chooseOutputFile());
        convertButton.addActionListener(e -> convert());
    }

    private void chooseInputFile() {
        JFileChooser fileChooser = new JFileChooser();
        int result = fileChooser.showOpenDialog(this);
        if (result == JFileChooser.APPROVE_OPTION) {
            inputFile = fileChooser.getSelectedFile();
            inputField.setText(inputFile.getAbsolutePath());
            
            // Auto-generate default output path (same directory as input file)
            String parentDir = inputFile.getParent();
            String originalName = inputFile.getName();
            
            // Extract filename without extension and append .mp4
            int dotIndex = originalName.lastIndexOf('.');
            String nameWithoutExt = (dotIndex == -1) ? originalName : originalName.substring(0, dotIndex);
            File defaultOutputFile = new File(parentDir, nameWithoutExt + ".mp4");
            
            outputField.setText(defaultOutputFile.getAbsolutePath());

            // Fetch tracks via FFmpeg
            loadTracks();
        }
    }

    private void chooseOutputFile() {
        JFileChooser fileChooser = new JFileChooser();
        
        // Start dialog in the current output directory or input directory by default
        String currentOutPath = outputField.getText();
        if (!currentOutPath.isEmpty()) {
            fileChooser.setSelectedFile(new File(currentOutPath));
        } else if (inputFile != null) {
            fileChooser.setCurrentDirectory(inputFile.getParentFile());
        }

        int result = fileChooser.showSaveDialog(this);
        if (result == JFileChooser.APPROVE_OPTION) {
            String path = fileChooser.getSelectedFile().getAbsolutePath();
            // Ensure the path ends with .mp4
            if (!path.toLowerCase().endsWith(".mp4")) {
                path += ".mp4";
            }
            outputField.setText(path);
        }
    }

    private void loadTracks() {
        audioTracks = new ArrayList<>();
        subtitleTracks = new ArrayList<>();
        
        // Run FFmpeg to extract stream metadata
        try {
            ProcessBuilder pb = new ProcessBuilder("ffmpeg", "-i", inputFile.getAbsolutePath());
            pb.redirectErrorStream(true);
            Process process = pb.start();

            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.contains("Audio:")) {
                    audioTracks.add(line);
                } else if (line.contains("Subtitle:")) {
                    subtitleTracks.add(line);
                }
            }

            // Populate audio combo box
            audioTrackCombo.removeAllItems();
            for (int i = 0; i < audioTracks.size(); i++) {
                audioTrackCombo.addItem("Track " + i + ": " + audioTracks.get(i));
            }

            // Populate subtitle combo box with a "None" option first
            subtitleTrackCombo.removeAllItems();
            subtitleTrackCombo.addItem("None (No hardsub)");
            for (int i = 0; i < subtitleTracks.size(); i++) {
                subtitleTrackCombo.addItem("Track " + i + ": " + subtitleTracks.get(i));
            }

        } catch (IOException e) {
            outputArea.append("Error loading tracks: " + e.getMessage() + "\n");
        }
    }

    private void convert() {
        // Validation checks
        if (inputFile == null || outputField.getText().isEmpty()) {
            outputArea.append("Please select input and output files.\n");
            return;
        }

        int audioIndex = audioTrackCombo.getSelectedIndex();
        int subtitleComboIndex = subtitleTrackCombo.getSelectedIndex();

        // Final safety check for file extension
        String outPath = outputField.getText();
        if (!outPath.toLowerCase().endsWith(".mp4")) {
            outPath += ".mp4";
            outputField.setText(outPath); 
        }

        File outputFile = new File(outPath);

        // Build the FFmpeg command dynamically using a List
        List<String> commandList = new ArrayList<>(Arrays.asList(
                "ffmpeg",
                "-i", inputFile.getAbsolutePath(),
                "-map", "0:v:0",
                "-map", "0:a:" + audioIndex
        ));

        // Add subtitle filter ONLY if a subtitle track is selected (index > 0)
        if (subtitleComboIndex > 0) {
            // Subtract 1 because index 0 is "None"
            int actualSubtitleIndex = subtitleComboIndex - 1; 
            
            // Escape path for FFmpeg subtitles filter
            String escapedInput = inputFile.getAbsolutePath()
                    .replace("\\", "/")
                    .replace(":", "\\:");

            String subtitlesFilter = "subtitles='" + escapedInput + ":si=" + actualSubtitleIndex + "'";
            commandList.add("-vf");
            commandList.add(subtitlesFilter);
            outputArea.append("Starting conversion WITH hardsubs...\n");
        } else {
            outputArea.append("Starting conversion WITHOUT hardsubs...\n");
        }

        // Add the rest of the encoding parameters
        commandList.addAll(Arrays.asList(
                "-c:v", "libx264",
                "-crf", "23",
                "-preset", "medium",
                "-c:a", "aac",
                "-b:a", "192k",
                outputFile.getAbsolutePath()
        ));

        // Convert List back to Array for ProcessBuilder
        String[] command = commandList.toArray(new String[0]);
        
        // Execute conversion in a separate thread to keep the GUI responsive
        new Thread(() -> runCommand(command)).start();
    }

    private void runCommand(String[] command) {
        try {
            ProcessBuilder pb = new ProcessBuilder(command);
            pb.redirectErrorStream(true);
            Process process = pb.start();
            BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()));
            String line;
            
            // Read FFmpeg output and update the text area
            while ((line = reader.readLine()) != null) {
                outputArea.append(line + "\n");
                // Auto-scroll to the bottom
                outputArea.setCaretPosition(outputArea.getDocument().getLength());
            }
            int exitCode = process.waitFor();
            outputArea.append("Conversion finished with exit code: " + exitCode + "\n");
        } catch (IOException | InterruptedException e) {
            outputArea.append("Error during conversion: " + e.getMessage() + "\n");
        }
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new MkvToMp4ConverterGUI().setVisible(true));
    }
}