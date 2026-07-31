package com.hotel.gui;

import com.hotel.AppContext;
import com.hotel.auth.AuthGuard;
import com.hotel.auth.SessionContext;
import com.hotel.concurrent.TaskRunner;
import com.hotel.service.AuthServiceClient;
import javafx.util.Callback;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import com.hotel.service.*;

import java.lang.reflect.Constructor;
import java.lang.reflect.InvocationTargetException;

public class ControllerFactory implements Callback<Class<?>, Object> {

    private static final Logger log = LoggerFactory.getLogger(ControllerFactory.class);

    private final AppContext appContext;

    public ControllerFactory(AppContext appContext) {
        this.appContext = appContext;
    }

    @Override
    public Object call(Class<?> controllerClass) {
        try {
            for (Constructor<?> ctor : controllerClass.getDeclaredConstructors()) {
                if (ctor.getParameterCount() == 0) continue;
                Object[] args = resolveArgs(ctor);
                if (args != null) {
                    ctor.setAccessible(true);
                    return ctor.newInstance(args);
                }
            }
            Constructor<?> def = controllerClass.getDeclaredConstructor();
            def.setAccessible(true);
            return def.newInstance();
        } catch (NoSuchMethodException | InstantiationException
                 | IllegalAccessException | InvocationTargetException e) {
            log.error("Failed to instantiate controller: {}", controllerClass.getName(), e);
            throw new RuntimeException("Failed to instantiate " + controllerClass.getName(), e);
        }
    }

    private Object[] resolveArgs(Constructor<?> ctor) {
        Class<?>[] paramTypes = ctor.getParameterTypes();
        Object[] args = new Object[paramTypes.length];
        for (int i = 0; i < paramTypes.length; i++) {
            Object dep = resolveDependency(paramTypes[i]);
            if (dep == null) return null;
            args[i] = dep;
        }
        return args;
    }

    private Object resolveDependency(Class<?> type) {
        if (type == AppContext.class) return appContext;
        if (type == SessionContext.class) return appContext.sessionContext();
        if (type == AuthGuard.class) return appContext.authGuard();
        if (type == AuthServiceClient.class) return appContext.authServiceClient();
        if (type == TaskRunner.class) return appContext.taskRunner();
        if (type == Router.class) return appContext.router();
        if (type == RoomServiceClient.class) return appContext.roomServiceClient();
        if (type == RoomTypeServiceClient.class) return appContext.roomTypeServiceClient();
        if (type == RoomCategoryServiceClient.class) return appContext.roomCategoryServiceClient();
        if (type == RoomStatusServiceClient.class) return appContext.roomStatusServiceClient();
        if (type == RoomTypePriceMultiplierServiceClient.class) return appContext.multiplierServiceClient();
        if (type == BookingServiceClient.class) return appContext.bookingServiceClient();
        if (type == BookingStatusServiceClient.class) return appContext.bookingStatusServiceClient();
        if (type == RoomTypeCache.class) return appContext.roomTypeCache();
        if (type == RoomCategoryCache.class) return appContext.roomCategoryCache();
        if (type == RoomStatusCache.class) return appContext.roomStatusCache();
        if (type == BookingStatusCache.class) return appContext.bookingStatusCache();
        if (type == UserServiceClient.class) return appContext.userServiceClient();
        if (type == RoleServiceClient.class) return appContext.roleServiceClient();
        if (type == AnalyticsServiceClient.class) return appContext.analyticsServiceClient();
        if (type == ForecastServiceClient.class) return appContext.forecastServiceClient();
        return null;
    }
}
