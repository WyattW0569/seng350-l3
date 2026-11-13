import java.awt.Rectangle;
import java.awt.Robot;
import java.awt.Toolkit;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.net.Inet4Address;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Random;
import javax.imageio.ImageIO;

import com.zeroc.Ice.ObjectAdapter;
import com.zeroc.Ice.ObjectPrx;
import com.zeroc.Ice.Util;

import Demo.BusMsg;
import Demo.BusObserverPrx;
import Demo.OCCManagerPrx;

public class Client {
    public static void main(String[] args) {
        if (args.length < 5) {
            System.err.println(
                    "Usage: java Client <busID> <maxImages> <frequencyMs> <generalInterestPercentage> <criticalPercentage>");
            System.exit(1);
        }

        try (com.zeroc.Ice.Communicator communicator = com.zeroc.Ice.Util.initialize(args, "client.cfg")) {

            Demo.OCCManagerPrx occManagerPrx = Demo.OCCManagerPrx
                    .checkedCast(communicator.propertyToProxy("ChatManager.Proxy"));

            if (occManagerPrx == null) {
                System.err.println("Invalid proxy for OCCManager");
                return;
            }

            try {
                int busID = Integer.parseInt(args[0]);
                int maxImages = Integer.parseInt(args[1]);
                int frequencyMs = Integer.parseInt(args[2]);
                int generalInterestPercentage = Integer.parseInt(args[3]);
                int criticalPercentage = Integer.parseInt(args[4]);

                // Set up local callback adapter and register as observer
                BusObserverImp observerImp = new BusObserverImp(occManagerPrx);
                ObjectAdapter adapter = communicator.createObjectAdapter("Callback");
                ObjectPrx objectPrx = adapter.add(observerImp, Util.stringToIdentity("Callback"));
                adapter.activate();

                BusObserverPrx prx = BusObserverPrx.uncheckedCast(objectPrx);
                occManagerPrx.subscribe(busID, prx);

                String hostname = Inet4Address.getLocalHost().getHostName();
                System.out.println("Host: " + hostname + " | Bus ID " + busID + " subscribed.");

                // Set up screenshot capture
                Robot robot = new Robot();
                Rectangle screenRect = new Rectangle(Toolkit.getDefaultToolkit().getScreenSize());
                DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
                Random random = new Random();

                // Capture 1 live screenshot at startup (only 1 system permission prompt!)
                System.out.println("Capturing initial screenshot...");
                BufferedImage screenshot = robot.createScreenCapture(screenRect);
                ByteArrayOutputStream baos = new ByteArrayOutputStream();
                ImageIO.write(screenshot, "jpg", baos);
                byte[] imagePayload = baos.toByteArray();
                System.out.println("Screenshot ready (" + imagePayload.length + " bytes). Starting transmission...");

                int limit = (maxImages == 0) ? 600 : maxImages;
                long totalLatencyMs = 0;

                for (int i = 0; i < limit; i++) {
                    try {
                        // 1. Determine tag based on probabilities
                        String timestamp = LocalDateTime.now().format(formatter);
                        int roll = random.nextInt(100);
                        String tag;
                        if (roll < criticalPercentage) {
                            tag = "CRITICAL";
                        } else if (roll < criticalPercentage + generalInterestPercentage) {
                            tag = "GENERALINTEREST";
                        } else {
                            tag = "NORMAL";
                        }

                        // 2. Build message
                        BusMsg msg = new BusMsg(busID, tag, timestamp, imagePayload);

                        // 3. Send message and measure round-trip latency
                        long startSend = System.currentTimeMillis();
                        occManagerPrx.sendMessage(msg);
                        long latency = System.currentTimeMillis() - startSend;
                        totalLatencyMs += latency;

                        // Sleep between sends (skip sleep after the last image)
                        if (i < limit - 1) {
                            Thread.sleep(frequencyMs);
                        }
                    } catch (Exception e) {
                        System.err.println("Failed to send on iteration " + i);
                        e.printStackTrace();
                    }
                }

                double avgLatencyMs = (double) totalLatencyMs / limit;
                System.out.printf("%n>>> Bus %d Finished %d messages | Average Latency: %.2f ms <<<%n",
                        busID, limit, avgLatencyMs);

                System.out.println("Waiting for remaining notifications...");
                communicator.waitForShutdown();

            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}