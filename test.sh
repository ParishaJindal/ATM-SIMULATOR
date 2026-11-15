#!/bin/bash
# ========================================================
# ATM Simulation System - Test Suite Runner
# Course: Programming in Java (25CSE0202)
# ========================================================

set -e
cd "$(dirname "$0")/backend"
echo "Running ATM Simulation System Unit & Concurrency Tests..."
mvn test
