package com.atm.labs.threads;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * LAB 4-6: Creating Threads using Thread subclass and Runnable implementation.
 * Demonstrates extending Thread, implementing Runnable, calling start(),
 * inspecting thread names, and concurrent loop execution.
 */
public class ThreadCreationDemo {

    /**
     * Approach 1: Extending java.lang.Thread directly.
     */
    public static class LedgerAuditThread extends Thread {
        private final int iterations;
        private final List<String> executionLog;

        public LedgerAuditThread(String name, int iterations, List<String> executionLog) {
            super(name);
            this.iterations = iterations;
            this.executionLog = executionLog;
        }

        @Override
        public void run() {
            for (int i = 1; i <= iterations; i++) {
                String entry = Thread.currentThread().getName() + " [extends Thread] -> iteration " + i;
                executionLog.add(entry);
                System.out.println(entry);
                try {
                    Thread.sleep(20);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    /**
     * Approach 2: Implementing java.lang.Runnable (preferred for separating task from thread).
     */
    public static class SettlementMonitorRunnable implements Runnable {
        private final int iterations;
        private final List<String> executionLog;

        public SettlementMonitorRunnable(int iterations, List<String> executionLog) {
            this.iterations = iterations;
            this.executionLog = executionLog;
        }

        @Override
        public void run() {
            for (int i = 1; i <= iterations; i++) {
                String entry = Thread.currentThread().getName() + " [implements Runnable] -> iteration " + i;
                executionLog.add(entry);
                System.out.println(entry);
                try {
                    Thread.sleep(20);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
    }

    /**
     * Executes both concurrent tasks and returns the recorded thread execution log.
     */
    public static List<String> runConcurrentDemo(int iterations) throws InterruptedException {
        List<String> log = Collections.synchronizedList(new ArrayList<>());

        Thread t1 = new LedgerAuditThread("VaultX-Audit-Thread", iterations, log);
        Thread t2 = new Thread(new SettlementMonitorRunnable(iterations, log), "VaultX-Monitor-Runnable");

        // Always call start() so JVM spawns new OS/virtual threads rather than running on main()
        t1.start();
        t2.start();

        t1.join();
        t2.join();
        return log;
    }

    public static void main(String[] args) throws InterruptedException {
        System.out.println("Main Thread: " + Thread.currentThread().getName());
        List<String> log = runConcurrentDemo(5);
        System.out.println("Total interleaved entries logged: " + log.size());
    }
}
