package com.hotel.service;

import com.hotel.room.v1.RoomCategory;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public class RoomCategoryCache {

    private static final Logger log = LoggerFactory.getLogger(RoomCategoryCache.class);

    private final RoomCategoryServiceClient client;

    private volatile Map<Long, RoomCategory> byId = Map.of();
    private volatile boolean loaded = false;

    public RoomCategoryCache(RoomCategoryServiceClient client) {
        this.client = client;
    }

    public synchronized void ensureLoaded() {
        if (loaded) return;
        refresh();
    }

    public synchronized void refresh() {
        log.debug("Refreshing room categories cache");
        List<RoomCategory> list = client.listRoomCategories();
        Map<Long, RoomCategory> idMap = new HashMap<>();
        for (RoomCategory c : list) {
            idMap.put(c.getId(), c);
        }
        this.byId = Map.copyOf(idMap);
        this.loaded = true;
        log.info("Loaded {} room categories", list.size());
    }

    public Optional<RoomCategory> findById(long id) {
        return Optional.ofNullable(byId.get(id));
    }

    public String nameOf(long id) {
        RoomCategory c = byId.get(id);
        return c != null ? c.getName() : "(?)";
    }

    public List<RoomCategory> all() {
        return List.copyOf(byId.values());
    }

    public void clear() {
        byId = Map.of();
        loaded = false;
    }
}
