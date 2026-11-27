public class Server {
    public static void main(String[] args) {
        try (com.zeroc.Ice.Communicator communicator = com.zeroc.Ice.Util.initialize(args, "server.cfg")) {
            com.zeroc.Ice.ObjectAdapter adapter = communicator.createObjectAdapter("Service");

            OCCManagerImp occManagerImp = new OCCManagerImp();
            com.zeroc.Ice.ObjectPrx basePrx = adapter.add(
                    occManagerImp, com.zeroc.Ice.Util.stringToIdentity("OCCManager"));
            adapter.activate();

            Demo.OCCManagerPrx occPrx = Demo.OCCManagerPrx.uncheckedCast(basePrx);

            // Dynamically register with the Broker
            Demo.BrokerPrx brokerPrx = Demo.BrokerPrx.checkedCast(
                    communicator.propertyToProxy("Broker.Proxy"));
            if (brokerPrx == null) {
                System.err.println("[Server] Failed to connect to Broker. Is Broker running?");
                return;
            }

            brokerPrx.registerServer("OCCManager", occPrx);
            System.out.println("[Server] OCCManager active and registered with Broker.");

            // Dynamically unregister from Broker when server shuts down
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    brokerPrx.unregisterServer("OCCManager");
                    System.out.println("[Server] Unregistered 'OCCManager' from Broker.");
                } catch (Exception e) {
                    System.err.println("[Server] Failed to unregister from Broker: " + e.getMessage());
                }
                communicator.shutdown();
            }));

            communicator.waitForShutdown();
        }
    }
}