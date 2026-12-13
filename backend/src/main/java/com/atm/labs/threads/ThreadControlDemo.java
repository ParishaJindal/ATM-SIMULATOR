package com.atm.labs.threads;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * LAB 7-9: Thread Control using sleep(), join(), and interrupt().
 * Runs three distinct threads demonstrating timed pauses, deterministic completion ordering
 * via join(), and interrupting a long-sleeping worker cleanly.
 */
public class ThreadControlDemo {

    public static class ControlResult {
        public final List<String> events;
        public final boolean thirdThreadInterrupted;

        public ControlResult(List<String> events, boolean thirdThreadInterrupted) {
            this.events = events;
            this.thirdThreadInterrupted = thirdThreadInterrupted;
        }
    }

    public static ControlResult runControlSequence() throws InterruptedException {
        List<String> events = Collections.synchronizedList(new ArrayList<>());
        final boolean[] wasInterrupted = {false};

        // Thread 1: Authentication pre-check with sleep()
        Thread authCheckThread = new Thread(() -> {
            events.add("T1-START");
            System.out.println("[T1 - AuthCheck] Starting session check...");
            try {
                Thread.sleep(60);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            System.out.println("[T1 - AuthCheck] Completed.");
            events.add("T1-END");
        }, "AuthCheck-Thread");

        // Thread 2: Balance sync waits for Thread 1 using join() before finishing
        Thread ledgerSyncThread = new Thread(() -> {
            events.add("T2-START");
            System.out.println("[T2 - LedgerSync] Waiting for T1 via join()...");
            try {
                authCheckThread.join();
                Thread.sleep(40);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
            System.out.println("[T2 - LedgerSync] Completed after T1.");
            events.add("T2-END");
        }, "LedgerSync-Thread");

        // Thread 3: Long-sleeping alert dispatcher interrupted cleanly via interrupt()
        Thread sleeperThread = new Thread(() -> {
            events.add("T3-SLEEPING");
            System.out.println("[T3 - AlertTimer] Entering long sleep (5000ms)...");
            try {
                Thread.sleep(5000);
                events.add("T3-WOKE-NORMALLY");
            } catch (InterruptedException e) {
                wasInterrupted[0] = true;
                System.out.println("[T3 - AlertTimer] Interrupted cleanly while sleeping! Handling shutdown.");
                events.add("T3-INTERRUPTED");
                Thread.currentThread().interrupt();
            }
        }, "AlertTimer-Thread");

        authCheckThread.start();
        ledgerSyncThread.start();
        sleeperThread.start();

        // Wait for T1 and T2 in order
        ledgerSyncThread.join();

        // Interrupt T3 once T1 and T2 finish
        System.out.println("[Main] Calling sleeperThread.interrupt()...");
        sleeperThread.interrupt();
        sleeperThread.join();

        return new ControlResult(events, wasInterrupted[0]);
    }

    public static void main(String[] args) throws InterruptedException {
        ControlResult res = runControlSequence();
        System.out.println("Recorded Sequence: " + res.events);
        System.out.println("Thread 3 interrupted cleanly: " + res.thirdThreadInterrupted);
    }
}
