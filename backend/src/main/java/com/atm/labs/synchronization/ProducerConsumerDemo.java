package com.atm.labs.synchronization;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Queue;

/**
 * LAB 19-21: Producer-Consumer using wait(), notify(), and notifyAll() on a Bounded Buffer.
 * Producer waits when buffer reaches capacity; Consumer waits when buffer is empty.
 */
public class ProducerConsumerDemo {

    /**
     * Thread-safe bounded queue implemented purely with intrinsic locks and wait/notifyAll.
     */
    public static class BoundedBuffer<T> {
        private final Queue<T> buffer = new ArrayDeque<>();
        private final int capacity;

        public BoundedBuffer(int capacity) {
            if (capacity <= 0) throw new IllegalArgumentException("Capacity must be positive.");
            this.capacity = capacity;
        }

        public synchronized void produce(T item) throws InterruptedException {
            // Always use a while-loop around wait() to protect against spurious wakeups
            while (buffer.size() == capacity) {
                System.out.println("[Producer] Buffer FULL (" + buffer.size() + "/" + capacity + "). Waiting...");
                wait();
            }
            buffer.offer(item);
            System.out.println("[Producer] Produced: " + item + " | Buffer size: " + buffer.size() + "/" + capacity);
            notifyAll(); // Wake waiting consumers (and any waiting threads safely)
        }

        public synchronized T consume() throws InterruptedException {
            while (buffer.isEmpty()) {
                System.out.println("[Consumer] Buffer EMPTY (0/" + capacity + "). Waiting...");
                wait();
            }
            T item = buffer.poll();
            System.out.println("[Consumer] Consumed: " + item + " | Buffer size: " + buffer.size() + "/" + capacity);
            notifyAll(); // Wake waiting producers
            return item;
        }

        public synchronized int size() {
            return buffer.size();
        }
    }

    public static List<String> runSimulation(int totalItems, int bufferCapacity) throws InterruptedException {
        BoundedBuffer<String> buffer = new BoundedBuffer<>(bufferCapacity);
        List<String> consumed = Collections.synchronizedList(new ArrayList<>());

        Thread producer = new Thread(() -> {
            try {
                for (int i = 1; i <= totalItems; i++) {
                    buffer.produce("TX-PACKET-" + i);
                    Thread.sleep(15);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "Producer-Thread");

        Thread consumer = new Thread(() -> {
            try {
                for (int i = 1; i <= totalItems; i++) {
                    String item = buffer.consume();
                    consumed.add(item);
                    Thread.sleep(25);
                }
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "Consumer-Thread");

        producer.start();
        consumer.start();

        producer.join();
        consumer.join();
        return consumed;
    }

    public static void main(String[] args) throws InterruptedException {
        List<String> consumed = runSimulation(8, 3);
        System.out.println("All items consumed cleanly (" + consumed.size() + "): " + consumed);
    }
}
