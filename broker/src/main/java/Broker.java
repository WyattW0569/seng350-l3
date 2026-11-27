public class Broker {
    public static void main(String[] args) {
        try (com.zeroc.Ice.Communicator communicator = com.zeroc.Ice.Util.initialize(args, "broker.cfg")) {
            com.zeroc.Ice.ObjectAdapter adapter = communicator.createObjectAdapter("BrokerAdapter");

            BrokerImp brokerImp = new BrokerImp();
            adapter.add(brokerImp, com.zeroc.Ice.Util.stringToIdentity("Broker"));
            adapter.activate();

            System.out.println("[Broker] Service Locator running on port 9000. Waiting for registrations...");
            communicator.waitForShutdown();
        }
    }
}