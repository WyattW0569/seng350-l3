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

    interface OCCManager {
        void subscribe(int busId, BusObserver* observer);
        StringSeq getState();
        void sendMessage(BusMsg msg);
    }
}