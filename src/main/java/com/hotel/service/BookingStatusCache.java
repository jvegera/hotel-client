package com.hotel.service;

import com.hotel.booking.v1.BookingStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class BookingStatusCache {

    private static final Logger log = LoggerFactory.getLogger(BookingStatusCache.class);

    public static final String CANCELLED = "CANCELLED";
    public static final String CONFIRMED = "CONFIRMED";
    public static final String PENDING = "PENDING";
    public static final String COMPLETED = "COMPLETED";

    private final BookingStatusServiceClient client;

    private volatile Map<Long, BookingStatus> byId = Map.of();
    private volatile Map<String, BookingStatus> byName = Map.of();
    private volatile boolean loaded = false;

    public BookingStatusCache(BookingStatusServiceClient client) {
        this.client = client;
    }

    public synchronized void ensureLoaded() {
        if (loaded) return;
        refresh();
    }

    public synchronized void refresh() {
        log.debug("Refreshing booking statuses cache");
        List<BookingStatus> list = client.listBookingStatuses();
        Map<Long, BookingStatus> idMap = new HashMap<>();
        Map<String, BookingStatus> nameMap = new HashMap<>();
        for (BookingStatus s : list) {
            idMap.put(s.getId(), s);
            nameMap.put(s.getName(), s);
        }
        this.byId = Map.copyOf(idMap);
        this.byName = Map.copyOf(nameMap);
        this.loaded = true;
        log.info("Loaded {} booking statuses", list.size());
    }

    public Optional<BookingStatus> findById(long id) {
        return Optional.ofNullable(byId.get(id));
    }

    public Optional<BookingStatus> findByName(String name) {
        return Optional.ofNullable(byName.get(name));
    }

    public String nameOf(long id) {
        BookingStatus s = byId.get(id);
        return s != null ? s.getName() : "(?)";
    }

    public Optional<Long> idOf(String name) {
        return findByName(name).map(BookingStatus::getId);
    }

    public List<BookingStatus> all() {
        return List.copyOf(byId.values());
    }

    public List<String> allNames() {
        return byName.keySet().stream().sorted().toList();
    }

    public void clear() {
        byId = Map.of();
        byName = Map.of();
        loaded = false;
    }
}
