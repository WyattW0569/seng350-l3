import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import com.zeroc.Ice.Current;
import Demo.BusObserverPrx;
import Demo.OCCManagerPrx;

public class BrokerImp implements Demo.Broker {

    // Thread-safe registries for active servers and clients
    private final Map<String, OCCManagerPrx> serverRegistry = new ConcurrentHashMap<>();
    private final Map<Integer, BusObserverPrx> clientRegistry = new ConcurrentHashMap<>();

    @Override
    public void registerServer(String serviceName, OCCManagerPrx serverPrx, Current current) {
        if (serviceName != null && serverPrx != null) {
            serverRegistry.put(serviceName, serverPrx);
            System.out.println("[Broker] Server registered: '" + serviceName + "' -> " + serverPrx);
        }
    }

    @Override
    public void unregisterServer(String serviceName, Current current) {
        if (serviceName != null && serverRegistry.remove(serviceName) != null) {
            System.out.println("[Broker] Server unregistered: '" + serviceName + "'");
        }
    }

    @Override
    public OCCManagerPrx locateServer(String serviceName, Current current) {
        OCCManagerPrx proxy = serverRegistry.get(serviceName);
        if (proxy == null) {
            System.err.println("[Broker] Lookup failed: service '" + serviceName + "' not found.");
        }
        return proxy;
    }

    @Override
    public void attachClient(int busId, BusObserverPrx observer, Current current) {
        if (observer != null) {
            clientRegistry.put(busId, observer);
            System.out.println("[Broker] Bus attached: " + busId + " (Active clients: " + clientRegistry.size() + ")");
        }
    }

    @Override
    public void detachClient(int busId, Current current) {
        if (clientRegistry.remove(busId) != null) {
            System.out.println("[Broker] Bus detached: " + busId + " (Active clients: " + clientRegistry.size() + ")");
        }
    }

    @Override
    public int getActiveClientCount(Current current) {
        return clientRegistry.size();
    }
}