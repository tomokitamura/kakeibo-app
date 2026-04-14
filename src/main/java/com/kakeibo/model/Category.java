package com.kakeibo.model;

public record Category(int id, String name, int sortOrder) {

    @Override
    public String toString() {
        return name;
    }
}
