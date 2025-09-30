import java.io.IOException;
import java.nio.file.Path;
import java.nio.file.Paths;

public class Main {
    public static void main(String[] args) throws IOException {
        System.out.println("Starting external merge sort...");
        ExternalMergeSort sorter = new ExternalMergeSort();
        
        Path currentDir = Paths.get("").toAbsolutePath();
        Path sourceDir = currentDir.resolve("merge_sort_test/source_files_1");
        Path outputFile = currentDir.resolve("merge_sort_test/output/final_merged_file.csv");
        
        sorter.process(sourceDir, outputFile);
        
        System.out.println("\nExecution finished. Check logs for details.");
    }
}
