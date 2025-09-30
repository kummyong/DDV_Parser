import java.io.IOException;
import java.lang.management.ManagementFactory;
import com.sun.management.OperatingSystemMXBean;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;

public class SystemMonitor {

    private static final OperatingSystemMXBean osBean = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);

    /**
     * 현재 JVM 메모리 및 특정 경로의 디스크 사용량을 로깅합니다.
     * @param context 로깅이 발생하는 시점 (예: "Process Start")
     * @param diskPath 디스크 사용량을 확인할 경로
     */
    public static void logStats(String context, Path diskPath) {
        logStats(context, diskPath, null, true);
    }

    /**
     * 현재 JVM 메모리 및 특정 경로의 디스크 사용량과 함께 소요 시간을 로깅합니다.
     * @param context 로깅이 발생하는 시점 (예: "Process End")
     * @param diskPath 디스크 사용량을 확인할 경로
     * @param durationMillis 소요 시간 (밀리초)
     */
    public static void logStats(String context, Path diskPath, Long durationMillis) {
        logStats(context, diskPath, durationMillis, true);
    }

    private static void logStats(String context, Path diskPath, Long durationMillis, boolean printFooter) {
        NumberFormat format = NumberFormat.getInstance();

        // CPU Load
        // getProcessCpuLoad()는 호출 시점의 CPU 사용량을 반환하므로, 더 정확한 측정을 위해 짧은 대기 시간을 둘 수 있습니다.
        // 첫 호출 시 -1.0을 반환할 수 있습니다.
        double processCpuLoad = osBean.getProcessCpuLoad();
        if (processCpuLoad < 0) {
            // CPU 사용량을 사용할 수 없거나 아직 준비되지 않은 경우, 잠시 후 다시 시도
            try {
                Thread.sleep(100);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            processCpuLoad = osBean.getProcessCpuLoad();
        }
        processCpuLoad *= 100;


        // JVM Memory
        Runtime runtime = Runtime.getRuntime();
        long maxMemory = runtime.maxMemory();
        long allocatedMemory = runtime.totalMemory();
        long freeMemory = runtime.freeMemory();
        long usedMemory = allocatedMemory - freeMemory;

        // Disk Space
        long totalSpace = 0;
        long freeSpace = 0;
        Path rootPath = null;
        try {
            Path absolutePath = diskPath.toAbsolutePath();
            rootPath = absolutePath.getRoot();
            FileStore store = Files.getFileStore(absolutePath);
            totalSpace = store.getTotalSpace();
            freeSpace = store.getUsableSpace();
        } catch (IOException e) {
            System.err.println("Could not get disk space information for " + diskPath + ": " + e.getMessage());
        }

        String header = String.format("----------[ CONTEXT: %s ]", context);
        System.out.println(header);

        System.out.printf("| CPU Load: %5.2f%% | Memory (MB) - Used: %-7s | Allocated: %-7s | Max: %-7s%n",
                processCpuLoad < 0 ? 0.0 : processCpuLoad,
                format.format(usedMemory / (1024 * 1024)),
                format.format(allocatedMemory / (1024 * 1024)),
                format.format(maxMemory / (1024 * 1024)));
        System.out.printf("| Disk (GB) - Free: %-7s | Total: %-7s | Path: %s%n",
                format.format(freeSpace / (1024 * 1024 * 1024)),
                format.format(totalSpace / (1024 * 1024 * 1024)),
                rootPath);

        // 소요 시간 출력
        if (durationMillis != null) {
            long minutes = (durationMillis / 1000) / 60;
            long seconds = (durationMillis / 1000) % 60;
            long millis = durationMillis % 1000;
            System.out.printf("| Process Time: %d min, %d sec, %d ms%n", minutes, seconds, millis);
        }

        if (printFooter) {
            StringBuilder footer = new StringBuilder();
            for (int i = 0; i < header.length(); i++) {
                footer.append("-");
            }
            System.out.println(footer.toString() + "\n");
        }
    }
}
