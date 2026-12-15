package io.github.oldmatex.keychange.shizuku;

// Runs in a process started by Shizuku with shell rights (see InjectService).
interface IInjectService {
    // Required by Shizuku: the transaction code 16777114 asks the service to exit.
    void destroy() = 16777114;

    // Sends one full key press (down then up) to the system. True if both events were accepted.
    boolean pressKey(int keyCode) = 1;
}
