package com.atm;

import com.atm.concurrency.ConcurrencySimulationDemo;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertTrue;

@DisplayName("Multithreading & Concurrency Simulation Test")
public class ConcurrencyTest {

    @Test
    @DisplayName("Simultaneous multi-threaded transactions execute without race conditions")
    public void testConcurrentTransactions() {
        boolean success = ConcurrencySimulationDemo.runSimulation();
        assertTrue(success, "Concurrency simulation should pass with exact expected balance");
    }
}

