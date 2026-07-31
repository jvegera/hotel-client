package com.hotel;

import com.hotel.auth.AuthGuard;
import com.hotel.auth.JwtParser;
import com.hotel.auth.SessionContext;
import com.hotel.concurrent.TaskRunner;
import com.hotel.grpc.AuthInterceptor;
import com.hotel.grpc.GrpcChannelFactory;
import com.hotel.service.AuthServiceClient;
import com.hotel.gui.ControllerFactory;
import com.hotel.gui.Router;
import io.grpc.ManagedChannel;
import javafx.stage.Stage;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import com.hotel.service.BookingServiceClient;
import com.hotel.service.BookingStatusCache;
import com.hotel.service.BookingStatusServiceClient;
import com.hotel.service.RoleServiceClient;
import com.hotel.service.RoomCategoryCache;
import com.hotel.service.RoomCategoryServiceClient;
import com.hotel.service.RoomServiceClient;
import com.hotel.service.RoomStatusCache;
import com.hotel.service.RoomStatusServiceClient;
import com.hotel.service.RoomTypeCache;
import com.hotel.service.RoomTypeServiceClient;
import com.hotel.service.RoomTypePriceMultiplierServiceClient;
import com.hotel.service.UserServiceClient;
import com.hotel.service.AnalyticsServiceClient;
import com.hotel.service.ForecastServiceClient;

import java.util.concurrent.TimeUnit;

public class AppContext {

    private static final Logger log = LoggerFactory.getLogger(AppContext.class);

    private static AppContext instance;

    private final SessionContext sessionContext;
    private final JwtParser jwtParser;
    private final ManagedChannel grpcChannel;
    private final ManagedChannel analyticsChannel;
    private final ManagedChannel forecastChannel;
    private final AuthServiceClient authServiceClient;
    private final AuthGuard authGuard;
    private final TaskRunner taskRunner;

    private Router router;
    private ControllerFactory controllerFactory;

    private final RoomServiceClient roomServiceClient;
    private final RoomTypeServiceClient roomTypeServiceClient;
    private final RoomCategoryServiceClient roomCategoryServiceClient;
    private final RoomStatusServiceClient roomStatusServiceClient;
    private final RoomTypePriceMultiplierServiceClient multiplierServiceClient;
    private final BookingServiceClient bookingServiceClient;
    private final BookingStatusServiceClient bookingStatusServiceClient;
    private final RoomTypeCache roomTypeCache;
    private final RoomCategoryCache roomCategoryCache;
    private final RoomStatusCache roomStatusCache;
    private final BookingStatusCache bookingStatusCache;
    private final UserServiceClient userServiceClient;
    private final RoleServiceClient roleServiceClient;
    private final AnalyticsServiceClient analyticsServiceClient;
    private final ForecastServiceClient forecastServiceClient;

    private AppContext() {
        log.info("Initializing AppContext");

        this.sessionContext = new SessionContext();
        this.jwtParser = new JwtParser();

        AuthInterceptor authInterceptor = new AuthInterceptor(sessionContext);

        String host = "localhost";
        int port = 8080;
        this.grpcChannel = GrpcChannelFactory.create(host, port, authInterceptor);
        log.info("gRPC channel created: {}:{}", host, port);

        int analyticsPort = 9095;
        this.analyticsChannel = GrpcChannelFactory.create(host, analyticsPort, authInterceptor);
        log.info("Analytics gRPC channel created: {}:{}", host, analyticsPort);

        int forecastPort = 9093;
        this.forecastChannel = GrpcChannelFactory.create(host, forecastPort, authInterceptor);
        log.info("Forecast gRPC channel created: {}:{}", host, forecastPort);

        this.authServiceClient = new AuthServiceClient(grpcChannel, sessionContext, jwtParser);
        this.authGuard = new AuthGuard(sessionContext, authServiceClient);

        this.roomServiceClient = new RoomServiceClient(grpcChannel, authGuard);
        this.roomTypeServiceClient = new RoomTypeServiceClient(grpcChannel, authGuard);
        this.roomCategoryServiceClient = new RoomCategoryServiceClient(grpcChannel, authGuard);
        this.roomStatusServiceClient = new RoomStatusServiceClient(grpcChannel, authGuard);
        this.multiplierServiceClient = new RoomTypePriceMultiplierServiceClient(grpcChannel, authGuard);
        this.bookingServiceClient = new BookingServiceClient(grpcChannel, authGuard);
        this.bookingStatusServiceClient = new BookingStatusServiceClient(grpcChannel, authGuard);
        this.roomTypeCache = new RoomTypeCache(roomTypeServiceClient);
        this.roomCategoryCache = new RoomCategoryCache(roomCategoryServiceClient);
        this.roomStatusCache = new RoomStatusCache(roomStatusServiceClient);
        this.bookingStatusCache = new BookingStatusCache(bookingStatusServiceClient);
        this.userServiceClient = new UserServiceClient(grpcChannel, authGuard);
        this.roleServiceClient = new RoleServiceClient(grpcChannel, authGuard);
        this.analyticsServiceClient = new AnalyticsServiceClient(analyticsChannel, authGuard);
        this.forecastServiceClient = new ForecastServiceClient(forecastChannel, authGuard);

        this.taskRunner = new TaskRunner();
    }

    public void initUi(Stage stage) {
        this.controllerFactory = new ControllerFactory(this);
        this.router = new Router(stage, sessionContext, controllerFactory);
    }

    public static synchronized AppContext init() {
        if (instance != null) {
            throw new IllegalStateException("AppContext already initialized");
        }
        instance = new AppContext();
        return instance;
    }

    public static AppContext get() {
        if (instance == null) {
            throw new IllegalStateException("AppContext not initialized. Call init() first.");
        }
        return instance;
    }

    public SessionContext sessionContext() { return sessionContext; }
    public ManagedChannel grpcChannel() { return grpcChannel; }
    public AuthServiceClient authServiceClient() { return authServiceClient; }
    public AuthGuard authGuard() { return authGuard; }
    public TaskRunner taskRunner() { return taskRunner; }
    public Router router() { return router; }

    public void shutdown() {
        log.info("Shutting down AppContext");
        if (taskRunner != null) {
            taskRunner.shutdown();
        }
        shutdownChannel(grpcChannel, "main");
        shutdownChannel(analyticsChannel, "analytics");
        shutdownChannel(forecastChannel, "forecast");
    }

    private void shutdownChannel(ManagedChannel channel, String name) {
        if (channel == null) return;
        channel.shutdown();
        try {
            if (!channel.awaitTermination(5, TimeUnit.SECONDS)) {
                log.warn("{} gRPC channel did not terminate in 5s, forcing shutdownNow()", name);
                channel.shutdownNow();
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            channel.shutdownNow();
        }
    }

    public RoomServiceClient roomServiceClient() { return roomServiceClient; }
    public RoomTypeServiceClient roomTypeServiceClient() { return roomTypeServiceClient; }
    public RoomCategoryServiceClient roomCategoryServiceClient() { return roomCategoryServiceClient; }
    public RoomStatusServiceClient roomStatusServiceClient() { return roomStatusServiceClient; }
    public RoomTypePriceMultiplierServiceClient multiplierServiceClient() { return multiplierServiceClient; }
    public BookingServiceClient bookingServiceClient() { return bookingServiceClient; }
    public BookingStatusServiceClient bookingStatusServiceClient() { return bookingStatusServiceClient; }
    public RoomTypeCache roomTypeCache() { return roomTypeCache; }
    public RoomCategoryCache roomCategoryCache() { return roomCategoryCache; }
    public RoomStatusCache roomStatusCache() { return roomStatusCache; }
    public BookingStatusCache bookingStatusCache() { return bookingStatusCache; }
    public UserServiceClient userServiceClient() { return userServiceClient; }
    public RoleServiceClient roleServiceClient() { return roleServiceClient; }
    public AnalyticsServiceClient analyticsServiceClient() { return analyticsServiceClient; }
    public ForecastServiceClient forecastServiceClient() { return forecastServiceClient; }
}
