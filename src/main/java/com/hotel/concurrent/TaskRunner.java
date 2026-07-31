package com.hotel.concurrent;

import com.hotel.util.ErrorHandler;
import javafx.concurrent.Task;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadFactory;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;

/**
 * Утилита для запуска фоновых задач с автоматической интеграцией в JAT.
 *
 * Использование:
 *   taskRunner.run(
 *       () -> roomService.listRooms(filter),    // выполняется в фоне
 *       rooms -> tableView.setItems(...)         // выполняется в JAT после успеха
 *   );
 *
 * Ошибки по умолчанию идут в ErrorHandler. Можно передать свой обработчик.
 */
public class TaskRunner {

    private static final Logger log = LoggerFactory.getLogger(TaskRunner.class);

    private final ExecutorService executor;

    public TaskRunner() {
        this.executor = Executors.newCachedThreadPool(daemonThreadFactory("task-runner"));
    }

    /** Возвращает Task — можно биндить к UI (runningProperty и т.п.). */
    public <T> Task<T> run(Callable<T> bgWork, Consumer<T> onSuccess) {
        return run(bgWork, onSuccess, ErrorHandler::handle);
    }

    public <T> Task<T> run(Callable<T> bgWork,
                           Consumer<T> onSuccess,
                           Consumer<Throwable> onError) {
        Task<T> task = new Task<>() {
            @Override
            protected T call() throws Exception {
                return bgWork.call();
            }
        };
        task.setOnSucceeded(e -> {
            try {
                onSuccess.accept(task.getValue());
            } catch (Exception ex) {
                log.error("Error in onSuccess handler", ex);
                ErrorHandler.handle(ex);
            }
        });
        task.setOnFailed(e -> {
            Throwable ex = task.getException();
            try {
                onError.accept(ex);
            } catch (Exception handlerEx) {
                log.error("Error in onError handler", handlerEx);
            }
        });
        executor.submit(task);
        return task;
    }

    public void shutdown() {
        log.info("Shutting down TaskRunner");
        executor.shutdown();
    }

    private static ThreadFactory daemonThreadFactory(String namePrefix) {
        AtomicLong counter = new AtomicLong();
        return r -> {
            Thread t = new Thread(r, namePrefix + "-" + counter.incrementAndGet());
            t.setDaemon(true);
            return t;
        };
    }
}