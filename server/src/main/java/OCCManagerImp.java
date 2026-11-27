import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;

import com.zeroc.Ice.Current;
import Demo.BusMsg;
import Demo.BusObserverPrx;
import Demo.OperatorViewPrx;

public class OCCManagerImp implements Demo.OCCManager {

    private final List<String> messages = new ArrayList<>();
    private final Map<Integer, BusObserverPrx> subscribers = new ConcurrentHashMap<>();
    private final Map<String, OperatorViewPrx> operators = new ConcurrentHashMap<>();
    private final String storageFolder = "./storage";

    private final AtomicInteger processedMessages = new AtomicInteger(0);
    private final AtomicInteger archivedMessages = new AtomicInteger(0);
    private final AtomicInteger dispatchedNotifications = new AtomicInteger(0);
    private final AtomicLong startTime = new AtomicLong(0);

    @Override
    public void subscribe(int busId, BusObserverPrx observer, Current current) {
        if (observer != null) {
            subscribers.put(busId, observer);
        }
    }

    @Override
    public void unsubscribe(int busId, Current current) {
        subscribers.remove(busId);
    }

    @Override
    public void subscribeOperator(String operatorId, OperatorViewPrx view, Current current) {
        if (operatorId != null && view != null) {
            operators.put(operatorId, view);
            System.out.println("[Server] OCC Operator View subscribed: " + operatorId);
        }
    }

    @Override
    public void unsubscribeOperator(String operatorId, Current current) {
        if (operatorId != null) {
            operators.remove(operatorId);
            System.out.println("[Server] OCC Operator View unsubscribed: " + operatorId);
        }
    }

    @Override
    public String[] getState(Current current) {
        synchronized (messages) {
            return messages.toArray(new String[0]);
        }
    }

    @Override
    public int getArchivedCount(Current current) {
        return archivedMessages.get();
    }

    @Override
    public void resetMetrics(Current current) {
        processedMessages.set(0);
        archivedMessages.set(0);
        dispatchedNotifications.set(0);
        startTime.set(0);
        System.out.println("[Server] Benchmark metrics reset.");
    }

    @Override
    public void sendMessage(BusMsg msg, Current current) {
        startTime.compareAndSet(0, System.currentTimeMillis());
        int count = processedMessages.incrementAndGet();

        // 1. Dynamically verify & create ./storage/<busId>/
        File busDir = new File(storageFolder + "/" + msg.busId);
        if (!busDir.exists()) {
            busDir.mkdirs();
        }

        // 2. Archive image with chronological unique filename
        String safeTime = msg.timestamp.replace(" ", "-").replace(":", "-");
        String filename = busDir.getPath() + "/" + msg.textTag + "-" + safeTime + "_" + count + ".jpg";

        try (FileOutputStream fos = new FileOutputStream(filename)) {
            fos.write(msg.image);
            archivedMessages.incrementAndGet();
        } catch (IOException e) {
            System.err.println("[Server] Failed to archive image for bus " + msg.busId + ": " + e.getMessage());
        }

        // 3. Decoupled event routing rules
        if ("GENERALINTEREST".equalsIgnoreCase(msg.textTag)) {
            broadcastNotification("GENERALINTEREST from " + msg.busId);
        } else if ("CRITICAL".equalsIgnoreCase(msg.textTag)) {
            notifyTargetBus(msg.busId, "ACTION for " + msg.busId);
            notifyOperators(msg);
        }
        // NORMAL and RISK messages are archived in ./storage/<busId>/ without bus
        // notifications

        if (count % 500 == 0) {
            printThroughput();
        }
    }

    private void broadcastNotification(String notification) {
        for (Map.Entry<Integer, BusObserverPrx> entry : subscribers.entrySet()) {
            try {
                entry.getValue().notifyCallback(notification);
                dispatchedNotifications.incrementAndGet();
            } catch (Exception e) {
                subscribers.remove(entry.getKey());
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
            }
        }
    }

    private void notifyOperators(BusMsg msg) {
        for (Map.Entry<String, OperatorViewPrx> entry : operators.entrySet()) {
            try {
                entry.getValue().displayCriticalAlert(msg.busId, msg.timestamp, msg.image);
            } catch (Exception e) {
                operators.remove(entry.getKey());
            }
        }
    }

    public void printThroughput() {
        long start = startTime.get();
        if (start == 0)
            return;
        double elapsedSec = (System.currentTimeMillis() - start) / 1000.0;
        if (elapsedSec > 0) {
            int totalMsgs = processedMessages.get();
            int totalNotifs = dispatchedNotifications.get();
            System.out.printf("[Server] Progress [%.1fs] -> Archived: %d/%d | Ingestion: %.2f msg/s | Notifs: %.2f/s%n",
                    elapsedSec, archivedMessages.get(), totalMsgs, totalMsgs / elapsedSec, totalNotifs / elapsedSec);
        }
    }
}