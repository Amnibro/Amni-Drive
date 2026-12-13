package com.amni.drive;
import java.util.Objects;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
public final class StateBox<T> {
    private volatile T value;
    private final CopyOnWriteArrayList<Consumer<T>> listeners = new CopyOnWriteArrayList<>();
    public StateBox(T initial) { this.value = initial; }
    public T get() { return value; }
    public void set(T next) {
        if (Objects.equals(value, next)) return;
        value = next;
        for (Consumer<T> l : listeners) {
            try { l.accept(next); } catch (Throwable ignored) {}
        }
    }
    public Runnable listen(Consumer<T> l) {
        listeners.add(l);
        try { l.accept(value); } catch (Throwable ignored) {}
        return () -> listeners.remove(l);
    }
}
