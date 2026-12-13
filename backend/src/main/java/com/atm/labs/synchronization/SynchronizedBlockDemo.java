package com.atm.labs.synchronization;

/**
 * LAB 16-18: Synchronized Block and Multiple Shared Tasks.
 * Demonstrates fine-grained synchronized blocks protecting independent resources separately
 * while leaving non-critical preparation steps unlocked, compared against coarse synchronized methods.
 */
public class SynchronizedBlockDemo {

    /**
     * Coarse-grained locking: every synchronized method locks the single 'this' monitor,
     * blocking unrelated balance updates and audit logging from executing concurrently.
     */
    public static class CoarseLockedService {
        private int ledgerBalance = 1000;
        private int auditCount = 0;

        public synchronized void updateLedger(int delta) {
            simulateNonCriticalPrep();
            ledgerBalance += delta;
        }

        public synchronized void recordAuditLog() {
            simulateNonCriticalPrep();
            auditCount++;
        }

        public synchronized int getLedgerBalance() {
            return ledgerBalance;
        }

        public synchronized int getAuditCount() {
            return auditCount;
        }
    }

    /**
     * Fine-grained synchronized blocks: non-critical preparation runs concurrently,
     * and two unrelated shared tasks lock separate dedicated lock objects.
     */
    public static class FineGrainedService {
        private final Object ledgerLock = new Object();
        private final Object auditLock = new Object();

        private int ledgerBalance = 1000;
        private int auditCount = 0;

        public void updateLedger(int delta) {
            // Unrelated preparation does not hold any lock
            simulateNonCriticalPrep();

            // Protect ONLY the critical state mutation
            synchronized (ledgerLock) {
                ledgerBalance += delta;
            }
        }

        public void recordAuditLog() {
            // Unrelated preparation runs in parallel
            simulateNonCriticalPrep();

            // Independent audit counter uses its own lock object
            synchronized (auditLock) {
                auditCount++;
            }
        }

        public int getLedgerBalance() {
            synchronized (ledgerLock) {
                return ledgerBalance;
            }
        }

        public int getAuditCount() {
            synchronized (auditLock) {
                return auditCount;
            }
        }
    }

    private static void simulateNonCriticalPrep() {
        try {
            Thread.sleep(10);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    public static void main(String[] args) throws InterruptedException {
        FineGrainedService fineService = new FineGrainedService();
        CoarseLockedService coarseService = new CoarseLockedService();

        long fineStart = System.currentTimeMillis();
        Thread f1 = new Thread(() -> {
            for (int i = 0; i < 10; i++) fineService.updateLedger(100);
        });
        Thread f2 = new Thread(() -> {
            for (int i = 0; i < 10; i++) fineService.recordAuditLog();
        });
        f1.start();
        f2.start();
        f1.join();
        f2.join();
        long fineElapsed = System.currentTimeMillis() - fineStart;

        long coarseStart = System.currentTimeMillis();
        Thread c1 = new Thread(() -> {
            for (int i = 0; i < 10; i++) coarseService.updateLedger(100);
        });
        Thread c2 = new Thread(() -> {
            for (int i = 0; i < 10; i++) coarseService.recordAuditLog();
        });
        c1.start();
        c2.start();
        c1.join();
        c2.join();
        long coarseElapsed = System.currentTimeMillis() - coarseStart;

        System.out.println("Fine-Grained Synchronized Blocks -> Balance: " + fineService.getLedgerBalance()
                + ", Audits: " + fineService.getAuditCount() + " (time: " + fineElapsed + "ms)");
        System.out.println("Coarse Synchronized Methods      -> Balance: " + coarseService.getLedgerBalance()
                + ", Audits: " + coarseService.getAuditCount() + " (time: " + coarseElapsed + "ms)");
    }
}
