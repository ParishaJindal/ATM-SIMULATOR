package com.atm.labs.threads;

import java.util.LinkedHashSet;
import java.util.Set;
import java.util.concurrent.CountDownLatch;

/**
 * LAB 10-12: Thread Lifecycle, State Observation (getState()), Daemon Threads, and Priorities.
 * Observes NEW, RUNNABLE, TIMED_WAITING, WAITING, and TERMINATED thread states,
 * plus demonstrates setDaemon(true) and setPriority().
 */
public class ThreadLifecycleDemo {

    public static class LifecycleReport {
        public final Set<Thread.State> observedStates;
        public final boolean daemonConfigured;
        public final int highPriorityValue;
        public final int lowPriorityValue;

        public LifecycleReport(Set<Thread.State> observedStates, boolean daemonConfigured,
                               int highPriorityValue, int lowPriorityValue) {
            this.observedStates = observedStates;
            this.daemonConfigured = daemonConfigured;
            this.highPriorityValue = highPriorityValue;
            this.lowPriorityValue = lowPriorityValue;
        }
    }

    public static LifecycleReport runLifecycleObservation() throws InterruptedException {
        Set<Thread.State> states = new LinkedHashSet<>();
        Object waitLock = new Object();
        CountDownLatch enteredRunnable = new CountDownLatch(1);
        CountDownLatch proceedToWait = new CountDownLatch(1);
        CountDownLatch inWaitingState = new CountDownLatch(1);

        Thread worker = new Thread(() -> {
            // Busy briefly so main observes RUNNABLE state
            enteredRunnable.countDown();
            long until = System.nanoTime() + 25_000_000L;
            while (System.nanoTime() < until) {
                Math.sqrt(12345.678);
            }

            try {
                proceedToWait.await();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            // Enter TIMED_WAITING via Thread.sleep()
            try {
                Thread.sleep(150);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }

            // Enter WAITING via wait()
            synchronized (waitLock) {
                inWaitingState.countDown();
                try {
                    waitLock.wait();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "Lifecycle-Worker");

        // 1. State before start() -> NEW
        states.add(worker.getState());
        System.out.println("Before start()        -> " + worker.getState());

        worker.start();

        // 2. RUNNABLE (observed immediately after thread begins work)
        enteredRunnable.await();
        states.add(worker.getState());
        System.out.println("While executing loop  -> " + worker.getState());
        proceedToWait.countDown();

        // 3. Poll briefly until TIMED_WAITING appears during Thread.sleep(150)
        long timedDeadline = System.currentTimeMillis() + 500;
        while (System.currentTimeMillis() < timedDeadline) {
            Thread.State s = worker.getState();
            if (s == Thread.State.TIMED_WAITING) {
                states.add(s);
                System.out.println("During Thread.sleep() -> " + s);
                break;
            }
            Thread.sleep(10);
        }

        // 4. Wait until worker reaches wait() -> WAITING
        inWaitingState.await();
        long waitDeadline = System.currentTimeMillis() + 500;
        while (System.currentTimeMillis() < waitDeadline) {
            Thread.State s = worker.getState();
            if (s == Thread.State.WAITING) {
                states.add(s);
                System.out.println("During Object.wait()  -> " + s);
                break;
            }
            Thread.sleep(5);
        }

        // Wake worker from WAITING and wait for TERMINATED
        synchronized (waitLock) {
            waitLock.notifyAll();
        }
        worker.join();
        states.add(worker.getState());
        System.out.println("After completion      -> " + worker.getState());

        // 5. Daemon thread and priorities demonstration
        Thread daemonMonitor = new Thread(() -> {
            while (!Thread.currentThread().isInterrupted()) {
                try {
                    Thread.sleep(100);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
        }, "VaultX-Daemon-Heartbeat");
        daemonMonitor.setDaemon(true); // JVM will not wait for daemon threads on exit
        daemonMonitor.setPriority(Thread.MIN_PRIORITY);

        Thread priorityTask = new Thread(() -> System.out.println(
                "Priority Task (" + Thread.currentThread().getName() + ") priority=" + Thread.currentThread().getPriority()),
                "HighPriority-Task");
        priorityTask.setPriority(Thread.MAX_PRIORITY);

        boolean isDaemon = daemonMonitor.isDaemon();
        int highPrio = priorityTask.getPriority();
        int lowPrio = daemonMonitor.getPriority();

        daemonMonitor.start();
        priorityTask.start();
        priorityTask.join();
        daemonMonitor.interrupt();

        System.out.println("Daemon Thread isDaemon=" + isDaemon + ", Priority=" + lowPrio);
        return new LifecycleReport(states, isDaemon, highPrio, lowPrio);
    }

    public static void main(String[] args) throws InterruptedException {
        LifecycleReport report = runLifecycleObservation();
        System.out.println("Observed Lifecycle States: " + report.observedStates);
    }
}
