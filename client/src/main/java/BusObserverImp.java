import com.zeroc.Ice.Current;
import Demo.OCCManagerPrx;

public class BusObserverImp implements Demo.BusObserver {

    private OCCManagerPrx server;

    public BusObserverImp(OCCManagerPrx srvr) {
        server = srvr;
    }

    @Override
    public void notifyCallback(String msg, Current current) {
        System.out.println("Notification Received: " + msg);
    }
}