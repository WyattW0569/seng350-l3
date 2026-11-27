import java.util.concurrent.atomic.AtomicInteger;
import com.zeroc.Ice.Current;

public class BusObserverImp implements Demo.BusObserver {

    private final int busId;
    private final boolean verbose;
    private final AtomicInteger generalInterestReceived = new AtomicInteger(0);
    private final AtomicInteger criticalAlertsReceived = new AtomicInteger(0);

    public BusObserverImp(int busId, boolean verbose) {
        this.busId = busId;
        this.verbose = verbose;
    }

    @Override
    public void notifyCallback(String msg, Current current) {
        if (msg != null) {
            if (msg.startsWith("GENERALINTEREST")) {
                generalInterestReceived.incrementAndGet();
            } else if (msg.startsWith("ACTION")) {
                criticalAlertsReceived.incrementAndGet();
            }
            if (verbose) {
                System.out.println("[Bus " + busId + "] Notification Received: " + msg);
            }
        }
    }

    public int getGeneralInterestReceived() {
        return generalInterestReceived.get();
    }

    public int getCriticalAlertsReceived() {
        return criticalAlertsReceived.get();
    }
}