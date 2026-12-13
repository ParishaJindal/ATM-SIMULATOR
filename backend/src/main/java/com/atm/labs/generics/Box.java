package com.atm.labs.generics;

/**
 * LAB 58: Generic Container Box<T> demonstrating type-safe storage and retrieval.
 *
 * @param <T> The type of value stored in the box.
 */
public class Box<T> {

    private T value;

    public void store(T value) {
        this.value = value;
    }

    public T get() {
        return value;
    }

    public boolean isEmpty() {
        return value == null;
    }

    @Override
    public String toString() {
        return "Box{value=" + value + "}";
    }
}
