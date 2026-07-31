package com.hotel.gui.controller.admin;

import com.hotel.auth.SessionContext;
import com.hotel.concurrent.TaskRunner;
import com.hotel.gui.Router;
import com.hotel.service.RoleServiceClient;
import com.hotel.service.UserServiceClient;
import com.hotel.user.v1.RoleResponse;
import com.hotel.user.v1.UserResponse;
import com.hotel.util.ErrorHandler;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.collections.ObservableList;
import javafx.fxml.FXML;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;
import java.util.Optional;

public class AdminUsersController {

    private static final Logger log = LoggerFactory.getLogger(AdminUsersController.class);

    private final UserServiceClient userServiceClient;
    private final RoleServiceClient roleServiceClient;
    private final SessionContext sessionContext;
    private final TaskRunner taskRunner;
    private final Router router;

    @FXML private TableView<UserResponse> usersTable;
    @FXML private TableColumn<UserResponse, String> idColumn;
    @FXML private TableColumn<UserResponse, String> usernameColumn;
    @FXML private TableColumn<UserResponse, String> firstNameColumn;
    @FXML private TableColumn<UserResponse, String> lastNameColumn;
    @FXML private TableColumn<UserResponse, String> rolesColumn;
    @FXML private TableColumn<UserResponse, Void> actionsColumn;
    @FXML private ProgressIndicator progress;

    private final ObservableList<UserResponse> rows = FXCollections.observableArrayList();
    private List<RoleResponse> availableRoles = List.of();

    public AdminUsersController(UserServiceClient userServiceClient,
                                RoleServiceClient roleServiceClient,
                                SessionContext sessionContext,
                                TaskRunner taskRunner,
                                Router router) {
        this.userServiceClient = userServiceClient;
        this.roleServiceClient = roleServiceClient;
        this.sessionContext = sessionContext;
        this.taskRunner = taskRunner;
        this.router = router;
    }

    @FXML
    private void initialize() {
        setupTable();
        reloadData();
    }

    private void setupTable() {
        usersTable.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        idColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                String.valueOf(cell.getValue().getId())));
        usernameColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                cell.getValue().getUsername()));
        firstNameColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                cell.getValue().getFirstName()));
        lastNameColumn.setCellValueFactory(cell -> new ReadOnlyStringWrapper(
                cell.getValue().getLastName()));
        rolesColumn.setCellValueFactory(cell -> {
            List<String> roles = cell.getValue().getRolesList();
            if (roles.isEmpty()) return new ReadOnlyStringWrapper("—");
            String display = roles.stream()
                    .map(com.hotel.util.LocaleHelper::localizeRole)
                    .collect(java.util.stream.Collectors.joining(", "));
            return new ReadOnlyStringWrapper(display);
        });
        actionsColumn.setCellFactory(col -> new ActionCell());
        usersTable.setItems(rows);
        usersTable.setPlaceholder(new Label("Нет пользователей."));
    }

    private void reloadData() {
        setLoading(true);
        taskRunner.run(
                () -> {
                    List<RoleResponse> roles = roleServiceClient.listRoles();
                    List<UserResponse> users = userServiceClient.listUsers();
                    return new LoadResult(users, roles);
                },
                result -> {
                    this.availableRoles = result.roles;
                    rows.setAll(result.users);
                    setLoading(false);
                },
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private void onToggleAdmin(UserResponse user) {
        boolean isCurrentlyAdmin = user.getRolesList().contains("ADMIN");
        String action = isCurrentlyAdmin ? "Снять роль ADMIN" : "Назначить роль ADMIN";

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                action + " для пользователя " + user.getUsername() + "?",
                ButtonType.OK, ButtonType.CANCEL);
        confirm.setHeaderText("Изменение роли");
        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) return;

        long adminRoleId = findRoleIdByName("ADMIN");
        if (adminRoleId <= 0) {
            ErrorHandler.showWarning("Ошибка", "Роль ADMIN не найдена в системе.");
            return;
        }

        setLoading(true);
        if (isCurrentlyAdmin) {
            taskRunner.run(
                    () -> { roleServiceClient.revokeRole(user.getId(), adminRoleId); return null; },
                    v -> reloadData(),
                    err -> { setLoading(false); ErrorHandler.handle(err); }
            );
        } else {
            taskRunner.run(
                    () -> { roleServiceClient.assignRole(user.getId(), adminRoleId); return null; },
                    v -> reloadData(),
                    err -> { setLoading(false); ErrorHandler.handle(err); }
            );
        }
    }

    private void onDeleteUser(UserResponse user) {
        SessionContext.CurrentUser currentUser = sessionContext.getCurrentUser();
        if (currentUser != null && currentUser.id() == user.getId()) {
            ErrorHandler.showWarning("Невозможно", "Вы не можете удалить собственную учётную запись.");
            return;
        }

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION,
                "Удалить пользователя " + user.getUsername() + "?",
                ButtonType.OK, ButtonType.CANCEL);
        confirm.setHeaderText("Подтверждение удаления");
        Optional<ButtonType> result = confirm.showAndWait();
        if (result.isEmpty() || result.get() != ButtonType.OK) return;

        setLoading(true);
        taskRunner.run(
                () -> { userServiceClient.deleteUser(user.getId()); return null; },
                v -> reloadData(),
                err -> { setLoading(false); ErrorHandler.handle(err); }
        );
    }

    private long findRoleIdByName(String name) {
        return availableRoles.stream()
                .filter(r -> r.getName().equalsIgnoreCase(name))
                .mapToLong(RoleResponse::getId)
                .findFirst()
                .orElse(0);
    }

    private void setLoading(boolean loading) {
        if (!Platform.isFxApplicationThread()) {
            Platform.runLater(() -> setLoading(loading));
            return;
        }
        progress.setVisible(loading);
        progress.setManaged(loading);
    }

    private record LoadResult(List<UserResponse> users, List<RoleResponse> roles) {}

    private final class ActionCell extends TableCell<UserResponse, Void> {
        private final Button roleBtn = new Button();
        private final Button deleteBtn = new Button("Удалить");
        private final HBox box = new HBox(4, roleBtn, deleteBtn);

        ActionCell() {
            roleBtn.getStyleClass().addAll("table-action-button", "primary-button");
            deleteBtn.getStyleClass().addAll("table-action-button", "danger-button");
            roleBtn.setOnAction(e -> {
                int idx = getIndex();
                if (idx >= 0 && idx < getTableView().getItems().size())
                    onToggleAdmin(getTableView().getItems().get(idx));
            });
            deleteBtn.setOnAction(e -> {
                int idx = getIndex();
                if (idx >= 0 && idx < getTableView().getItems().size())
                    onDeleteUser(getTableView().getItems().get(idx));
            });
        }

        @Override
        protected void updateItem(Void item, boolean empty) {
            super.updateItem(item, empty);
            if (empty || getIndex() >= getTableView().getItems().size()) {
                setGraphic(null);
                return;
            }
            UserResponse user = getTableView().getItems().get(getIndex());
            boolean isAdmin = user.getRolesList().contains("ADMIN");
            roleBtn.setText(isAdmin ? "Снять Admin" : "Дать Admin");
            setGraphic(box);
        }
    }
}
