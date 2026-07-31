package com.hotel.service;

import com.hotel.room.v1.RoomType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class RoomTypeCache {

    private static final Logger log = LoggerFactory.getLogger(RoomTypeCache.class);

    private final RoomTypeServiceClient client;

    private volatile Map<Long, RoomType> byId = Map.of();
    private volatile boolean loaded = false;

    public RoomTypeCache(RoomTypeServiceClient client) {
        this.client = client;
    }

    public synchronized void ensureLoaded() {
        if (loaded) return;
        refresh();
    }

    public synchronized void refresh() {
        log.debug("Refreshing room types cache");
        List<RoomType> list = client.listRoomTypes();
        Map<Long, RoomType> idMap = new HashMap<>();
        for (RoomType t : list) {
            idMap.put(t.getId(), t);
        }
        this.byId = Map.copyOf(idMap);
        this.loaded = true;
        log.info("Loaded {} room types", list.size());
    }

    public Optional<RoomType> findById(long id) {
        return Optional.ofNullable(byId.get(id));
    }

    public List<RoomType> all() {
        return List.copyOf(byId.values());
    }

    public void clear() {
        byId = Map.of();
        loaded = false;
    }
}
