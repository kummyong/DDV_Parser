
import java.io.BufferedReader;
import java.io.BufferedWriter;
import java.io.FileReader;
import java.io.FileWriter;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.PriorityQueue;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.stream.Collectors;
import java.util.stream.Stream;


public class ExternalMergeSort {

    private static final int BATCH_SIZE = 500;
    private static final String TEMP_DIR_PREFIX = "merge-temp-";

    /**
     * K개의 정렬된 파일을 하나의 정렬된 파일로 병합합니다.
     *
     * @param sourceFiles 병합할 파일 목록
     * @param outputFile  병합 결과 파일
     * @throws IOException 파일 입출력 오류 발생 시
     */
    public static void mergeKSortedFiles(List<Path> sourceFiles, Path outputFile) throws IOException {
        System.out.printf("  - Merging %d files into %s%n", sourceFiles.size(), outputFile.getFileName());

        PriorityQueue<FileRecordReader> pq = new PriorityQueue<>();

        // 각 파일을 읽어 PriorityQueue에 추가
        for (Path file : sourceFiles) {
            try {
                FileRecordReader reader = new FileRecordReader(file);
                if (reader.hasNext()) {
                    pq.add(reader);
                } else {
                    reader.close(); // 빈 파일은 바로 닫음
                }
            } catch (IOException e) {
                System.err.println("Error reading initial line from " + file + ": " + e.getMessage());
            }
        }

        try (BufferedWriter writer = new BufferedWriter(new FileWriter(outputFile.toFile()))) {
            while (!pq.isEmpty()) {
                FileRecordReader reader = pq.poll();
                writer.write(reader.peek());
                writer.newLine();

                reader.pop(); // 다음 줄 읽기

                if (reader.hasNext()) {
                    pq.add(reader); // 다음 줄이 있으면 다시 큐에 추가
                } else {
                    reader.close(); // 파일 끝에 도달하면 리더 닫기
                }
            }
        } finally {
            // 큐에 남아있을 수 있는 리더들을 모두 닫음 (예외 발생 시)
            while (!pq.isEmpty()) {
                pq.poll().close();
            }
        }
    }

    /**
     * 지정된 디렉터리의 모든 파일을 병합하여 최종 결과 파일을 생성합니다.
     *
     * @param sourceDir      원본 파일들이 있는 디렉터리
     * @param outputFilePath 최종 결과 파일 경로
     * @throws IOException 파일 입출력 오류 발생 시
     */
    public void process(Path sourceDir, Path outputFilePath) throws IOException {
        long totalStartTime = System.nanoTime();
        SystemMonitor.logStats("Process Start", sourceDir);

        if (!Files.isDirectory(sourceDir)) {
            System.err.println("Source directory does not exist: " + sourceDir);
            return;
        }

        List<Path> sourceFiles;
        try (Stream<Path> stream = Files.list(sourceDir)) {
            sourceFiles = stream.filter(Files::isRegularFile).collect(Collectors.toList());
        }

        if (sourceFiles.isEmpty()) {
            System.out.println("No files to merge.");
            return;
        }

        // 임시 디렉터리 생성
        Path tempDir = Files.createTempDirectory(sourceDir.getParent(), TEMP_DIR_PREFIX);
        System.out.println("Created temporary directory: " + tempDir);

        int round = 1;
        List<Path> filesToMerge = new ArrayList<>(sourceFiles);

        while (filesToMerge.size() > 1) {
            long roundStartTime = System.nanoTime();
            SystemMonitor.logStats(String.format("Start of Round %d", round), tempDir);
            System.out.printf("%n--- Round %d (Merging %d files) ---%n", round, filesToMerge.size());
            
            List<Path> nextRoundFiles = new ArrayList<>();
            int batchNum = 0;

            int numThreads = Runtime.getRuntime().availableProcessors() / 2;
            ExecutorService executor = Executors.newFixedThreadPool(numThreads);
            List<Future<Path>> futures = new ArrayList<>();

            for (int i = 0; i < filesToMerge.size(); i += BATCH_SIZE) {
                List<Path> batch = filesToMerge.subList(i, Math.min(i + BATCH_SIZE, filesToMerge.size()));
                Path intermediateFile = tempDir.resolve(String.format("round-%d-batch-%d.tmp", round, batchNum++));
                
                Callable<Path> mergeTask = () -> {
                    mergeKSortedFiles(batch, intermediateFile);
                    return intermediateFile;
                };
                futures.add(executor.submit(mergeTask));
            }

            try {
                for (Future<Path> future : futures) {
                    nextRoundFiles.add(future.get());
                }
            } catch (InterruptedException | ExecutionException e) {
                executor.shutdownNow();
                Thread.currentThread().interrupt();
                throw new IOException("Error during parallel merge", e);
            } finally {
                executor.shutdown();
            }

            // 이전 라운드의 임시 파일들 삭제 (첫 라운드는 소스 파일이므로 삭제 안 함)
            if (round > 1) {
                for (Path oldTempFile : filesToMerge) {
                    Files.delete(oldTempFile);
                }
            }

            long roundEndTime = System.nanoTime();
            long roundDuration = (roundEndTime - roundStartTime) / 1_000_000;
            SystemMonitor.logStats(String.format("End of Round %d", round), tempDir, roundDuration);

            filesToMerge = nextRoundFiles;
            round++;
        }

        // 최종 결과 파일 처리
        if (!filesToMerge.isEmpty()) {
            Path finalFile = filesToMerge.get(0);
            Files.createDirectories(outputFilePath.getParent());
            Files.move(finalFile, outputFilePath, StandardCopyOption.REPLACE_EXISTING);
            System.out.printf("%n--- Done ---%nFinal merged file created at: %s%n", outputFilePath);
        }

        // 임시 디렉터리 삭제
        Files.delete(tempDir);
        System.out.println("Deleted temporary directory: " + tempDir);

        long totalEndTime = System.nanoTime();
        long totalDuration = (totalEndTime - totalStartTime) / 1_000_000;
        SystemMonitor.logStats("Process End", outputFilePath.getParent(), totalDuration);
    }


    /**
     * 파일을 한 줄씩 읽고, PriorityQueue에서 정렬하기 위한 래퍼 클래스
     */
    private static class FileRecordReader implements Comparable<FileRecordReader>, AutoCloseable {
        private final BufferedReader reader;
        private String currentLine;
        private final Path filePath;

        public FileRecordReader(Path path) throws IOException {
            this.filePath = path;
            this.reader = new BufferedReader(new FileReader(path.toFile()));
            this.currentLine = reader.readLine();
        }

        public boolean hasNext() {
            return currentLine != null;
        }

        public String peek() {
            return currentLine;
        }

        public void pop() throws IOException {
            currentLine = reader.readLine();
        }

        @Override
        public void close() throws IOException {
            if (reader != null) {
                reader.close();
            }
        }

        @Override
        public int compareTo(FileRecordReader other) {
            // 타임스탬프(첫 번째 필드)를 기준으로 비교
            return this.currentLine.compareTo(other.currentLine);
        }

        @Override
        public String toString() {
            return "FileRecordReader{" +
                    "currentLine='" + currentLine + '\'' +
                    ", filePath=" + filePath.getFileName() +
                    '}';
        }
    }
}