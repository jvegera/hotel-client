package com.hotel.service;

import com.hotel.room.v1.RoomStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class RoomStatusCache {

    private static final Logger log = LoggerFactory.getLogger(RoomStatusCache.class);

    private final RoomStatusServiceClient client;

    private volatile Map<Long, RoomStatus> byId = Map.of();
    private volatile boolean loaded = false;

    public RoomStatusCache(RoomStatusServiceClient client) {
        this.client = client;
    }

    public synchronized void ensureLoaded() {
        if (loaded) return;
        refresh();
    }

    public synchronized void refresh() {
        log.debug("Refreshing room statuses cache");
        List<RoomStatus> list = client.listRoomStatuses();
        Map<Long, RoomStatus> idMap = new HashMap<>();
        for (RoomStatus s : list) {
            idMap.put(s.getId(), s);
        }
        this.byId = Map.copyOf(idMap);
        this.loaded = true;
        log.info("Loaded {} room statuses", list.size());
    }

    public Optional<RoomStatus> findById(long id) {
        return Optional.ofNullable(byId.get(id));
    }

    public String nameOf(long id) {
        RoomStatus s = byId.get(id);
        return s != null ? s.getName() : "(?)";
    }

    public List<RoomStatus> all() {
        return List.copyOf(byId.values());
    }

    public void clear() {
        byId = Map.of();
        loaded = false;
    }
}
