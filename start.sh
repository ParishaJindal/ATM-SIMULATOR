#!/bin/bash
# ========================================================
# ATM Simulation System - Startup Script
# Course: Programming in Java (25CSE0202)
# ========================================================

set -e

# Detect Java 21+ binary
if [ -x "/opt/homebrew/opt/openjdk/bin/java" ]; then
    JAVA_CMD="/opt/homebrew/opt/openjdk/bin/java"
elif [ -x "/Library/Java/JavaVirtualMachines/jdk-26.jdk/Contents/Home/bin/java" ]; then
    JAVA_CMD="/Library/Java/JavaVirtualMachines/jdk-26.jdk/Contents/Home/bin/java"
elif command -v java >/dev/null 2>&1; then
    JAVA_CMD="java"
else
    echo "Error: Java 21+ runtime not found. Please install OpenJDK."
    exit 1
fi

JAR_PATH="backend/target/atm-simulation-system-1.0.0.jar"

if [ ! -f "$JAR_PATH" ]; then
    echo "Executable jar not found. Building with Maven..."
    mvn package -DskipTests
fi

echo "Starting ATM Simulation System on http://localhost:8080 using: $JAVA_CMD"
exec "$JAVA_CMD" -jar "$JAR_PATH"

