package ru.hackathon.friends.http;

import java.util.List;

/** Общий ответ-список: {"items":[...]}. */
public record Items<T>(List<T> items) {
    public Items {
        items = List.copyOf(items);
    }
}
