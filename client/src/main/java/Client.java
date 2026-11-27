import java.awt.Color;
import java.awt.Graphics2D;
import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileWriter;
import java.io.PrintWriter;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;
import java.util.Random;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;

import com.zeroc.Ice.ObjectAdapter;
import com.zeroc.Ice.ObjectPrx;
import com.zeroc.Ice.Util;

import Demo.BrokerPrx;
import Demo.BusMsg;
import Demo.BusObserverPrx;
import Demo.OCCManagerPrx;

public class Client {

    private static byte[] captureOrGenerateImage() throws Exception {
        BufferedImage image;
        try {
            System.out.println("[Harness] Capturing live screenshot...");
            Robot robot = new Robot();
            Rectangle screenRect = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
            image = robot.createScreenCapture(screenRect);
        } catch (Throwable t) {
            // Fallback for headless nodes (generates a 1920x1080 JPG)
            System.out.println("[Harness] Headless environment detected; generating 1920x1080 test frame...");
            image = new BufferedImage(1920, 1080, BufferedImage.TYPE_INT_RGB);
            Graphics2D g = image.createGraphics();
            g.setColor(Color.DARK_GRAY);
            g.fillRect(0, 0, 1920, 1080);
            g.setColor(Color.WHITE);
            g.drawString("PTS Simulated Camera Frame", 100, 100);
            g.dispose();
        }
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        ImageIO.write(image, "jpg", baos);
        return baos.toByteArray();
    }

    public static void main(String[] args) {
        if (args.length < 5) {
            System.err.println(
                    "Usage: java -jar client.jar <numBuses> <msgsPerBus> <frequencyMs> <generalInterest%> <critical%> [risk%]");
            System.exit(1);
        }

        int numBuses = Integer.parseInt(args[0]);
        int msgsPerBus = Integer.parseInt(args[1]);
        int frequencyMs = Integer.parseInt(args[2]);
        int generalInterestPct = Integer.parseInt(args[3]);
        int criticalPct = Integer.parseInt(args[4]);
        int riskPct = (args.length >= 6) ? Integer.parseInt(args[5]) : 0;
        boolean verbose = (numBuses <= 4);

        try (com.zeroc.Ice.Communicator communicator = Util.initialize(args, "client.cfg")) {

            // 1. Connect to Broker (NO hardcoded server IP/port!)
            BrokerPrx brokerPrx = BrokerPrx.checkedCast(communicator.propertyToProxy("Broker.Proxy"));
            if (brokerPrx == null) {
                System.err.println("[Harness] Could not connect to Broker. Is Broker running?");
                return;
            }

            // 2. Dynamically locate OCCManager server through the Broker
            OCCManagerPrx occManagerPrx = brokerPrx.locateServer("OCCManager");
            if (occManagerPrx == null) {
                System.err.println("[Harness] Broker could not locate 'OCCManager'. Is Server running?");
                return;
            }
            System.out.println("[Harness] Dynamically resolved OCCManager via Broker: " + occManagerPrx);

            // Reset server metrics for a clean benchmark run
            occManagerPrx.resetMetrics();

            // 3. Capture 1 shared screenshot payload
            byte[] imagePayload = captureOrGenerateImage();
            System.out.println("[Harness] Frame ready (" + imagePayload.length + " bytes). Preparing " + numBuses
                    + " simulated buses...");

            // 4. Create local callback adapter for all simulated buses
            ObjectAdapter adapter = communicator.createObjectAdapter("Callback");
            adapter.activate();

            List<Integer> busIds = new ArrayList<>();
            List<BusObserverImp> observers = new ArrayList<>();

            // Attach & subscribe all simulated buses
            for (int b = 0; b < numBuses; b++) {
                int busId = 101 + b;
                BusObserverImp observerImp = new BusObserverImp(busId, verbose);
                ObjectPrx objPrx = adapter.add(observerImp, Util.stringToIdentity("BusObserver_" + busId));
                BusObserverPrx observerPrx = BusObserverPrx.uncheckedCast(objPrx);

                brokerPrx.attachClient(busId, observerPrx);
                occManagerPrx.subscribe(busId, observerPrx);

                busIds.add(busId);
                observers.add(observerImp);
            }
            System.out.println("[Harness] All " + numBuses + " buses attached to Broker & subscribed to OCC.");

            // 5. Prepare concurrency & metric collectors
            Queue<Double> allLatencies = new ConcurrentLinkedQueue<>();
            Queue<Double> criticalLatencies = new ConcurrentLinkedQueue<>();
            Queue<String> rawCsvRows = new ConcurrentLinkedQueue<>();
            AtomicInteger totalDispatched = new AtomicInteger(0);
            AtomicInteger totalGenInterestDispatched = new AtomicInteger(0);

            CountDownLatch startLatch = new CountDownLatch(1);
            CountDownLatch doneLatch = new CountDownLatch(numBuses);
            ExecutorService pool = Executors.newFixedThreadPool(numBuses);
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

            for (int b = 0; b < numBuses; b++) {
                final int busId = busIds.get(b);
                pool.submit(() -> {
                    Random random = new Random();
                    try {
                        startLatch.await();
                        for (int i = 0; i < msgsPerBus; i++) {
                            String timestamp = LocalDateTime.now().format(formatter);
                            int roll = random.nextInt(100);
                            String tag;
                            if (roll < criticalPct) {
                                tag = "CRITICAL";
                            } else if (roll < criticalPct + generalInterestPct) {
                                tag = "GENERALINTEREST";
                                totalGenInterestDispatched.incrementAndGet();
                            } else if (roll < criticalPct + generalInterestPct + riskPct) {
                                tag = "RISK";
                            } else {
                                tag = "NORMAL";
                            }

                            BusMsg msg = new BusMsg(busId, tag, timestamp, imagePayload);
                            totalDispatched.incrementAndGet();

                            long t0 = System.nanoTime();
                            try {
                                occManagerPrx.sendMessage(msg);
                                double latencyMs = (System.nanoTime() - t0) / 1_000_000.0;
                                allLatencies.add(latencyMs);
                                if ("CRITICAL".equals(tag)) {
                                    criticalLatencies.add(latencyMs);
                                }
                                rawCsvRows.add(
                                        busId + "," + (i + 1) + "," + tag + "," + String.format("%.3f", latencyMs));
                            } catch (Exception e) {
                                System.err.println("[Bus " + busId + "] Send failed: " + e.getMessage());
                            }

                            if (frequencyMs > 0 && i < msgsPerBus - 1) {
                                Thread.sleep(frequencyMs);
                            }
                        }
                    } catch (InterruptedException ie) {
                        Thread.currentThread().interrupt();
                    } finally {
                        doneLatch.countDown();
                    }
                });
            }

            // Launch all buses simultaneously!
            System.out.println("[Harness] Starting benchmark (" + numBuses + " buses x " + msgsPerBus + " msgs)...");
            long benchStart = System.nanoTime();
            startLatch.countDown();
            doneLatch.await();
            double totalDurationSec = (System.nanoTime() - benchStart) / 1_000_000_000.0;
            pool.shutdown();

            // Short grace period for any trailing callbacks
            Thread.sleep(500);

            // 6. Compute all 4 Deliverable 2 Performance Metrics
            int dispatched = totalDispatched.get();
            int archivedOnServer = occManagerPrx.getArchivedCount();
            double throughput = archivedOnServer / totalDurationSec;

            // Mean Latency & Jitter (Standard Deviation)
            double sum = 0.0;
            for (double l : allLatencies)
                sum += l;
            double meanLatency = allLatencies.isEmpty() ? 0.0 : sum / allLatencies.size();

            double sqDiffSum = 0.0;
            for (double l : allLatencies) {
                double diff = l - meanLatency;
                sqDiffSum += diff * diff;
            }
            double jitterStdDev = allLatencies.isEmpty() ? 0.0 : Math.sqrt(sqDiffSum / allLatencies.size());

            double critSum = 0.0;
            for (double l : criticalLatencies)
                critSum += l;
            double critMeanLatency = criticalLatencies.isEmpty() ? 0.0 : critSum / criticalLatencies.size();

            // Success Rates (Exact formulas from Section 3.2)
            double archiveSuccessRate = dispatched > 0 ? ((double) archivedOnServer / dispatched) * 100.0 : 0.0;

            long totalGenReceived = 0;
            for (BusObserverImp obs : observers) {
                totalGenReceived += obs.getGeneralInterestReceived();
            }
            int genDispatched = totalGenInterestDispatched.get();
            double genInterestSuccessRate = genDispatched > 0
                    ? (((double) totalGenReceived / numBuses) / genDispatched) * 100.0
                    : 100.0;

            // 7. Dynamically detach all clients from Broker & Server
            for (int busId : busIds) {
                occManagerPrx.unsubscribe(busId);
                brokerPrx.detachClient(busId);
            }
            System.out.println("[Harness] All " + numBuses + " buses detached cleanly.");

            // 8. Print Summary
            System.out.println("\n================ BENCHMARK SUMMARY (" + numBuses + " BUSES) ================");
            System.out.printf("Duration:                       %.2f s%n", totalDurationSec);
            System.out.printf("Messages Dispatched / Archived: %d / %d%n", dispatched, archivedOnServer);
            System.out.printf("Throughput:                     %.2f msg/sec%n", throughput);
            System.out.printf("Overall Mean Latency:           %.2f ms%n", meanLatency);
            System.out.printf("CRITICAL Mean Latency (RTT):    %.2f ms%n", critMeanLatency);
            System.out.printf("Jitter (Latency StdDev):        %.2f ms%n", jitterStdDev);
            System.out.printf("Archiving Success Rate:         %.2f%%%n", archiveSuccessRate);
            System.out.printf("GENERALINTEREST Success Rate:   %.2f%%%n", genInterestSuccessRate);
            System.out.println("=================================================================\n");

            // 9. Export Raw CSV Logs & Summary CSV
            File benchDir = new File("./benchmarks");
            if (!benchDir.exists())
                benchDir.mkdirs();

            String runStamp = LocalDateTime.now().format(DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss"));
            String rawCsvPath = "./benchmarks/raw_latencies_" + numBuses + "buses_" + runStamp + ".csv";
            try (PrintWriter pw = new PrintWriter(new FileWriter(rawCsvPath))) {
                pw.println("busId,seq,tag,latencyMs");
                for (String row : rawCsvRows) {
                    pw.println(row);
                }
            }

            File summaryFile = new File("./benchmarks/benchmark_summary.csv");
            boolean writeHeader = !summaryFile.exists();
            try (PrintWriter pw = new PrintWriter(new FileWriter(summaryFile, true))) {
                if (writeHeader) {
                    pw.println(
                            "Timestamp,NumBuses,MsgsPerBus,FrequencyMs,TotalDispatched,Archived,DurationSec,ThroughputMsgSec,MeanLatencyMs,CriticalMeanLatencyMs,JitterStdDevMs,ArchiveSuccessRatePct,GenInterestSuccessRatePct");
                }
                pw.printf("%s,%d,%d,%d,%d,%d,%.3f,%.3f,%.3f,%.3f,%.3f,%.2f,%.2f%n",
                        runStamp, numBuses, msgsPerBus, frequencyMs, dispatched, archivedOnServer,
                        totalDurationSec, throughput, meanLatency, critMeanLatency, jitterStdDev,
                        archiveSuccessRate, genInterestSuccessRate);
            }
            System.out.println("[Harness] Exported raw CSV: " + rawCsvPath);
            System.out.println("[Harness] Updated summary:  ./benchmarks/benchmark_summary.csv");

        } catch (Exception e) {
            e.printStackTrace();
        }
    }
}