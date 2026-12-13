package com.amni.drive.wire;
public interface AaByteIo {
    void write(byte[] bytes) throws Exception;
    byte[] waitDrain(long timeoutMs);
    boolean isAlive();
    void close();
}
