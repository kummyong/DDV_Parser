import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.Random;
import java.util.stream.Stream;

public class SampleDataGenerator {

    /**
     * 100~500 라인 사이의 랜덤한 길이를 가진 테스트용 시계열 파일을 생성합니다.
     *
     * @param dir       파일을 생성할 디렉터리
     * @param numFiles  생성할 파일 수
     * @throws IOException
     */
    public static void generateDummyFiles(Path dir, int numFiles) throws IOException {
        System.out.printf("Generating %d dummy files with random lines (100-500)...\n", numFiles);
        Instant timestamp = Instant.parse("2023-01-01T00:00:00.00Z");
        Random rand = new Random();

        for (int i = 0; i < numFiles; i++) {
            int numLines = rand.nextInt(401) + 100; // 100에서 500 사이의 난수 생성
            Path filePath = dir.resolve(String.format("timeseries_data_%04d.csv", i));
            try (BufferedWriter writer = new BufferedWriter(new FileWriter(filePath.toFile()))) {
                for (int j = 0; j < numLines; j++) {
                    // 각 파일의 타임스탬프가 겹치도록 조정하여 정렬 테스트가 잘 되도록 함
                    Instant lineTime = timestamp.plus((long) j * numFiles + i, ChronoUnit.SECONDS);
                    double value = Math.random() * 1000;
                    writer.write(String.format("%s,%.4f", lineTime.toString(), value));
                    writer.newLine();
                }
            }
        }
        System.out.println("Dummy file generation complete.");
    }

    /**
     * 디렉터리와 그 하위 내용을 모두 삭제합니다.
     *
     * @param dir 삭제할 디렉터리 경로
     * @throws IOException
     */
    public static void deleteDirectory(Path dir) throws IOException {
        if (!Files.exists(dir)) return;
        try (Stream<Path> walk = Files.walk(dir)) {
            walk.sorted(Comparator.reverseOrder())
                .map(Path::toFile)
                .forEach(File::delete);
        }
    }

    /**
     * 샘플 데이터 생성, 병합 정렬 실행, 정리를 모두 수행하는 main 메서드
     */
    public static void main(String[] args) throws IOException {
        Path baseDir = Paths.get("D:", "workspace_java", "DDV Parser", "merge_sort_test");
        Path sourceDir = baseDir.resolve("source_files");
        Path outputDir = baseDir.resolve("output");
        Path outputFile = outputDir.resolve("final_merged_file.csv");

        // 사용법: java SampleDataGenerator [clean]
        if (args.length > 0 && "clean".equalsIgnoreCase(args[0])) {
            System.out.println("Cleaning up sample data directory...");
            deleteDirectory(baseDir);
            System.out.println("Directory cleaned.");
            return;
        }
        
        // 1. 테스트 환경 설정 및 샘플 데이터 생성
        SystemMonitor.logStats("Process Start", baseDir);
        System.out.println("--- Setting up test environment ---");
        deleteDirectory(baseDir);
        Files.createDirectories(sourceDir);
        Files.createDirectories(outputDir);
        // 파일당 라인 수를 랜덤으로 생성하도록 수정됨 (20000개 파일)
        generateDummyFiles(sourceDir, 20000);
        SystemMonitor.logStats("After File Generation", sourceDir);

        // 2. 병합 프로세스 실행
        System.out.println("\n--- Starting merge process ---");
        long startTime = System.currentTimeMillis();

        ExternalMergeSort sorter = new ExternalMergeSort();
        sorter.process(sourceDir, outputFile);

        long endTime = System.currentTimeMillis();
        long duration = endTime - startTime;

        SystemMonitor.logStats("Process End", baseDir, duration);
    }
}