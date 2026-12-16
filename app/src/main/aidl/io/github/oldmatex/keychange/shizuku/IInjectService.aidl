package io.github.oldmatex.keychange.shizuku;

// Runs in a process started by Shizuku with shell rights (see InjectService).
interface IInjectService {
    // Required by Shizuku: the transaction code 16777114 asks the service to exit.
    void destroy() = 16777114;

    // Sends one full key press (down then up) to the system. True if both events were accepted.
    boolean pressKey(int keyCode) = 1;

    // Records the system log for [seconds] (1-60) and returns only the lines that mention refresh or e-ink words.
    // Used once, by "Learn refresh", to find the device's refresh broadcast.
    String captureLog(int seconds) = 2;

    // The system's recent broadcast history ("dumpsys activity broadcasts"), reduced to the lines that mention refresh or
    // e-ink words. Some devices (Onyx Boox) send their refresh broadcast without writing it to the log.
    String broadcastHistory() = 3;
}
