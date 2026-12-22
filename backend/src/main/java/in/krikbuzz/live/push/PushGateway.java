package in.krikbuzz.live.push;

interface PushGateway {
    String publicKey();
    int send(String endpoint, String key, String auth, byte[] payload);
}
