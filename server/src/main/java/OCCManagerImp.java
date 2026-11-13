import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import com.zeroc.Ice.Current;
import Demo.BusObserverPrx;
import Demo.BusMsg;

public class OCCManagerImp implements Demo.OCCManager {

    private List<String> messages;
    private final Map<Integer, BusObserverPrx> subscribers = new ConcurrentHashMap<>();
    private final String teamFolder = "./team4";

    // for part 2
    private final AtomicInteger processedMessages = new AtomicInteger(0);
    private final AtomicInteger dispatchedNotifications = new AtomicInteger(0);
    private long startTime = 0;

    OCCManagerImp() {
        messages = new ArrayList<>();
    }

    @Override
    public void subscribe(int busId, BusObserverPrx observer, Current current) {
        if (observer != null) {
            subscribers.put(busId, observer);
            System.out.println("Bus " + busId + " subscribed. Total subscribers: " + subscribers.size());
        }
    }

    @Override
    public String[] getState(Current current) {
        System.out.println("GetState");
        String[] state = new String[messages.size()];

        for (int i = 0; i < state.length; i++) {
            state[i] = messages.get(i);
        }
        return state;
    }

    @Override
    public void sendMessage(BusMsg msg, Current current) {
        // ensure team folder exists: ./team4/<busId>/
        File busDir = new File(teamFolder + "/" + msg.busId);
        if (!busDir.exists()) {
            busDir.mkdirs();
        }

        int count = processedMessages.incrementAndGet();
        if (count == 1) {
            startTime = System.currentTimeMillis();
        }

        // format: texttag-YYYY-MM-DD-H24:MI:SS.jpg
        String safeTime = msg.timestamp.replace(" ", "-");
        String filename = busDir.getPath() + "/" + msg.textTag + "-" + safeTime + ".jpg";

        try (FileOutputStream fos = new FileOutputStream(filename)) {
            fos.write(msg.image);
        } catch (IOException e) {
            System.err.println("Failed to write image for bus " + msg.busId + ": " + e.getMessage());
        }

        // routing rules
        if ("GENERALINTEREST".equalsIgnoreCase(msg.textTag)) {
            String notification = "GENERALINTEREST from " + msg.busId;
            broadcastNotification(notification);
        } else if ("CRITICAL".equalsIgnoreCase(msg.textTag)) {
            String alert = "ACTION for " + msg.busId;
            notifyTargetBus(msg.busId, alert);
        }

        if (count % 50 == 0) {
            printThroughput();
        }

        if (count == 600 || count == 1800 || count == 2400) {
            printFinalSummary();
        }
    }

    private void broadcastNotification(String notification) {
        for (Map.Entry<Integer, BusObserverPrx> entry : subscribers.entrySet()) {
            try {
                entry.getValue().notifyCallback(notification);
                dispatchedNotifications.incrementAndGet();
            } catch (Exception e) {
                subscribers.remove(entry.getKey());
                System.out.println("Removed unreachable bus " + entry.getKey());
            }
        }
    }

    private void notifyTargetBus(int busId, String alert) {
        BusObserverPrx target = subscribers.get(busId);
        if (target != null) {
            try {
                target.notifyCallback(alert);
                dispatchedNotifications.incrementAndGet();
            } catch (Exception e) {
                subscribers.remove(busId);
                System.out.println("Removed unreachable bus " + busId);
            }
        } else {
            System.err.println("Target bus " + busId + " not found in subscribers.");
        }
    }

    public void printThroughput() {
        double elapsedSec = (System.currentTimeMillis() - startTime) / 1000.0;
        if (elapsedSec > 0) {
            int totalMsgs = processedMessages.get();
            int totalNotifs = dispatchedNotifications.get();
            double msgThroughput = totalMsgs / elapsedSec;
            double notifThroughput = totalNotifs / elapsedSec;

            System.out.printf("Throughput [%.1fs] -> Ingestion: %.2f msg/sec | Notifications: %.2f msg/sec%n",
                    elapsedSec, msgThroughput, notifThroughput);
        }
    }

    public void printFinalSummary() {
        double elapsedSec = (System.currentTimeMillis() - startTime) / 1000.0;
        int totalMsgs = processedMessages.get();
        int totalNotifs = dispatchedNotifications.get();
        double msgThroughput = totalMsgs / elapsedSec;
        double notifThroughput = totalNotifs / elapsedSec;

        System.out.println("\n=================== BENCHMARK COMPLETE ===================");
        System.out.printf("Total Elapsed Time:         %.2f s%n", elapsedSec);
        System.out.printf("Total Messages Processed:   %d%n", totalMsgs);
        System.out.printf("Message Throughput:         %.2f msg/sec%n", msgRate(msgThroughput));
        System.out.printf("Total Notifications Sent:   %d%n", totalNotifs);
        System.out.printf("Notification Throughput:    %.2f notif/sec%n", notifThroughput);
        System.out.println("==========================================================\n");
    }

    private double msgRate(double rate) {
        return rate;
    }

}
