
import java.io.BufferedReader;
import java.io.FileReader;
import java.io.IOException;

public class VerifySort {

    public static void main(String[] args) {
        if (args.length == 0) {
            System.err.println("Usage: java VerifySort <file_path>");
            System.exit(1);
        }

        String filePath = args[0];
        System.out.println("Verifying file: " + filePath);

        try (BufferedReader reader = new BufferedReader(new FileReader(filePath))) {
            String previousLine = null;
            String currentLine;
            long lineNumber = 0;

            // Read first line
            previousLine = reader.readLine();
            if (previousLine != null) {
                lineNumber = 1;
            }

            while ((currentLine = reader.readLine()) != null) {
                lineNumber++;
                // Timestamps are ISO-8601 format, so simple string comparison is sufficient.
                if (previousLine.compareTo(currentLine) > 0) {
                    System.err.printf("Verification FAILED: File is not sorted correctly.%n");
                    System.err.printf("  - Line %d: %s%n", lineNumber - 1, previousLine);
                    System.err.printf("  - Line %d: %s%n", lineNumber, currentLine);
                    System.exit(1);
                }
                previousLine = currentLine;
            }

            System.out.printf("Verification SUCCESS: File is correctly sorted. (%,d lines checked)%n", lineNumber);

        } catch (IOException e) {
            System.err.println("Error reading file: " + e.getMessage());
            e.printStackTrace();
            System.exit(1);
        }
    }
}
