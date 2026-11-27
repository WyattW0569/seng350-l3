module Demo
{
    sequence<string> StringSeq;
    sequence<byte> ImgPayload;

    struct BusMsg {
        int busId;
        string textTag;
        string timestamp;
        ImgPayload image;
    };

    interface BusObserver {
        void notifyCallback(string msg);
    }

    interface OperatorView {
        void displayCriticalAlert(int busId, string timestamp, ImgPayload image);
    }

    interface OCCManager {
        void subscribe(int busId, BusObserver* observer);
        void unsubscribe(int busId);
        void subscribeOperator(string operatorId, OperatorView* view);
        void unsubscribeOperator(string operatorId);
        StringSeq getState();
        void sendMessage(BusMsg msg);
        int getArchivedCount();
        void resetMetrics();
    }

    interface Broker {
        void registerServer(string serviceName, OCCManager* server);
        void unregisterServer(string serviceName);
        OCCManager* locateServer(string serviceName);
        void attachClient(int busId, BusObserver* observer);
        void detachClient(int busId);
        int getActiveClientCount();
    }
}