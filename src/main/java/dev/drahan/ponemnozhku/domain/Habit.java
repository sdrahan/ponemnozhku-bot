package dev.drahan.ponemnozhku.domain;

public record Habit(long id, long userId, String name, Schedule schedule) {
}
