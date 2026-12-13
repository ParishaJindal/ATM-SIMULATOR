package com.atm.labs.executors;

import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * LAB 25-27: Callable<Integer>, Future.get(), and ScheduledExecutorService.
 * Computes factorial, square, and range sum concurrently via Callable/Future,
 * and runs a delayed task via ScheduledExecutorService.
 */
public class CallableFutureDemo {

    public static class CalculationResults {
        public final int factorial;
        public final int square;
        public final int sum;
        public final boolean scheduledTaskRan;

        public CalculationResults(int factorial, int square, int sum, boolean scheduledTaskRan) {
            this.factorial = factorial;
            this.square = square;
            this.sum = sum;
            this.scheduledTaskRan = scheduledTaskRan;
        }
    }

    public static CalculationResults runCalculations(int factorialInput, int squareInput, int sumLimit)
            throws ExecutionException, InterruptedException {

        ExecutorService pool = Executors.newFixedThreadPool(3);
        ScheduledExecutorService scheduler = Executors.newScheduledThreadPool(1);

        try {
            Callable<Integer> factorialTask = () -> {
                int result = 1;
                for (int i = 2; i <= factorialInput; i++) {
                    result *= i;
                }
                System.out.println("[Callable-Factorial] factorial(" + factorialInput + ") = " + result
                        + " on " + Thread.currentThread().getName());
                return result;
            };

            Callable<Integer> squareTask = () -> {
                int result = squareInput * squareInput;
                System.out.println("[Callable-Square] square(" + squareInput + ") = " + result
                        + " on " + Thread.currentThread().getName());
                return result;
            };

            Callable<Integer> sumTask = () -> {
                int result = 0;
                for (int i = 1; i <= sumLimit; i++) {
                    result += i;
                }
                System.out.println("[Callable-Sum] sum(1.." + sumLimit + ") = " + result
                        + " on " + Thread.currentThread().getName());
                return result;
            };

            Future<Integer> f1 = pool.submit(factorialTask);
            Future<Integer> f2 = pool.submit(squareTask);
            Future<Integer> f3 = pool.submit(sumTask);

            int fact = f1.get();
            int sq = f2.get();
            int sm = f3.get();

            // Schedule a delayed health check task using ScheduledExecutorService
            CountDownLatch scheduledDone = new CountDownLatch(1);
            final boolean[] ran = {false};
            scheduler.schedule(() -> {
                ran[0] = true;
                System.out.println("[ScheduledExecutorService] Delayed report generated on "
                        + Thread.currentThread().getName());
                scheduledDone.countDown();
            }, 150, TimeUnit.MILLISECONDS);

            scheduledDone.await(5, TimeUnit.SECONDS);
            return new CalculationResults(fact, sq, sm, ran[0]);
        } finally {
            pool.shutdown();
            scheduler.shutdown();
            pool.awaitTermination(5, TimeUnit.SECONDS);
            scheduler.awaitTermination(5, TimeUnit.SECONDS);
        }
    }

    public static void main(String[] args) throws ExecutionException, InterruptedException {
        CalculationResults res = runCalculations(6, 12, 100);
        System.out.printf("Results -> Factorial(6)=%d, Square(12)=%d, Sum(1..100)=%d, Scheduled=%s%n",
                res.factorial, res.square, res.sum, res.scheduledTaskRan);
    }
}
