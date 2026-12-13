package com.atm.labs.executors;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

/**
 * LAB 22-24: ExecutorService and Fixed Thread Pool.
 * Submits multiple Runnable tasks to Executors.newFixedThreadPool(), prints worker thread names,
 * and demonstrates graceful shutdown() + awaitTermination().
 */
public class ExecutorServiceDemo {

    public static List<String> runFixedPoolTasks(int poolSize, int taskCount) throws InterruptedException {
        ExecutorService executor = Executors.newFixedThreadPool(poolSize);
        List<String> executionRecords = Collections.synchronizedList(new ArrayList<>());

        try {
            for (int i = 1; i <= taskCount; i++) {
                final int taskId = i;
                executor.submit(() -> {
                    String msg = "Task #" + taskId + " executed by thread: " + Thread.currentThread().getName();
                    executionRecords.add(msg);
                    System.out.println(msg);
                    try {
                        Thread.sleep(30);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
        } finally {
            // Stop accepting new tasks; let queued tasks finish
            executor.shutdown();
            boolean terminated = executor.awaitTermination(10, TimeUnit.SECONDS);
            if (!terminated) {
                executor.shutdownNow();
            }
            System.out.println("Executor terminated cleanly: " + terminated);
        }

        return executionRecords;
    }

    public static void main(String[] args) throws InterruptedException {
        List<String> records = runFixedPoolTasks(3, 6);
        System.out.println("Completed " + records.size() + " tasks on fixed thread pool.");
    }
}
