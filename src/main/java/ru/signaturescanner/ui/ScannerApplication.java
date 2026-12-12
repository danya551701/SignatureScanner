package ru.signaturescanner.ui;

import javafx.application.Application;
import javafx.application.Platform;
import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.concurrent.Task;
import javafx.geometry.Insets;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.*;
import javafx.stage.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import ru.signaturescanner.model.*;
import ru.signaturescanner.repository.SignatureRepository;
import ru.signaturescanner.service.FileScanner;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Интерфейс JavaFX для управления сигнатурами и поиска файлов без их запуска. */
public final class ScannerApplication extends Application {
    private static final Logger LOG = LogManager.getLogger(ScannerApplication.class);
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm:ss")
            .withZone(ZoneId.systemDefault());
    private Stage stage;
    private SignatureRepository repository;
    private final TextField path = new TextField();
    private final ListView<Signature> choices = new ListView<>();
    private final TableView<Signature> signatures = new TableView<>();
    private final TableView<FoundFile> results = new TableView<>();
    private final CheckBox recursive = new CheckBox("Включая вложенные папки");
    private final Button start = new Button("Начать поиск");
    private final Button stop = new Button("Остановить");
    private final Button export = new Button("Экспорт CSV");
    private final Label status = new Label("Готово к поиску");
    private final ProgressBar progress = new ProgressBar(0);
    private final TextArea details = new TextArea();
    private final AtomicBoolean cancellation = new AtomicBoolean();
    private Task<ScanResult> active;

    /** Инициализирует хранилище и открывает окно программы. */
    @Override public void start(Stage primaryStage) {
        stage = primaryStage;
        try {
            repository = new SignatureRepository(Paths.get(System.getProperty("user.home"),
                    ".signature-scanner", "signatures.db"));
            TabPane tabs = new TabPane();
            tabs.getTabs().addAll(new Tab("Поиск файлов", searchPane()),
                    new Tab("База сигнатур", databasePane()));
            tabs.setTabClosingPolicy(TabPane.TabClosingPolicy.UNAVAILABLE);
            VBox root = new VBox(8, tabs);
            VBox.setVgrow(tabs, Priority.ALWAYS);
            root.setPadding(new Insets(16));
            Scene scene = new Scene(root, 1120, 800);
            scene.getStylesheets().add(getClass().getResource("/scanner.css").toExternalForm());
            stage.setScene(scene);
            stage.setTitle("SignatureScanner");
            stage.setMinWidth(820);
            stage.setMinHeight(740);
            reload();
            stage.show();
            LOG.info("Application started");
        } catch (Exception ex) {
            error("Не удалось запустить приложение", ex);
            Platform.exit();
        }
    }

    /** Создаёт элементы поиска, индикатор и таблицу результатов с подробностями. */
    private VBox searchPane() {
        path.setPromptText("Путь к папке или файлу");
        HBox.setHgrow(path, Priority.ALWAYS);
        Button folder = new Button("Папка...");
        folder.setOnAction(e -> chooseFolder());
        Button file = new Button("Файл...");
        file.setOnAction(e -> chooseFile());
        choices.getSelectionModel().setSelectionMode(SelectionMode.MULTIPLE);
        choices.setMinHeight(150);
        choices.setPrefHeight(174);
        choices.setMaxHeight(174);
        choices.setFixedCellSize(26);
        Button all = new Button("Выбрать все");
        all.setOnAction(e -> choices.getSelectionModel().selectAll());
        recursive.setSelected(true);
        start.getStyleClass().add("primary");
        start.setOnAction(e -> beginScan());
        stop.setDisable(true);
        stop.setOnAction(e -> { cancellation.set(true); stop.setDisable(true); });
        export.setDisable(true);
        export.setOnAction(e -> exportCsv());
        configureResults();
        progress.setMaxWidth(Double.MAX_VALUE);
        details.setEditable(false);
        details.setWrapText(true);
        details.setPrefRowCount(3);
        details.setMinHeight(90);
        details.setPrefHeight(96);
        details.setMaxHeight(110);
        results.getSelectionModel().selectedItemProperty().addListener((o, a, b) -> showDetails(b));
        HBox pathRow = new HBox(8, path, folder, file);
        pathRow.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        HBox actions = new HBox(10, all, recursive, start, stop, export);
        actions.setAlignment(javafx.geometry.Pos.CENTER_LEFT);
        status.getStyleClass().add("scan-status");
        VBox pane = new VBox(8, new Label("Путь поиска"), pathRow,
                new Label("Сигнатуры (Ctrl / Shift для выбора нескольких)"), choices,
                actions, progress, status,
                results, new Label("Метаданные выбранного файла"), details);
        VBox.setVgrow(results, Priority.ALWAYS);
        pane.setPadding(new Insets(12));
        return pane;
    }

    /** Настраивает столбцы таблицы результатов. */
    private void configureResults() {
        results.getColumns().add(column("Имя файла", FoundFile::name, 150));
        results.getColumns().add(column("Тип", f -> f.signature().name(), 170));
        results.getColumns().add(column("Полный путь", f -> f.path().toString(), 340));
        results.getColumns().add(column("Байт", f -> Long.toString(f.size()), 95));
        results.getColumns().add(column("Изменён", f -> DATE.format(f.modified()), 155));
        results.setPlaceholder(new Label("Нет результатов"));
        results.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        results.setMinHeight(110);
    }

    /** Создаёт вкладку управления сигнатурами в базе данных. */
    private VBox databasePane() {
        signatures.getColumns().add(column("Название", Signature::name, 300));
        signatures.getColumns().add(column("HEX", Signature::displayHex, 330));
        signatures.getColumns().add(column("Смещение (байт)", s -> Integer.toString(s.offset()), 160));
        signatures.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY);
        Button add = new Button("Добавить");
        add.getStyleClass().add("primary");
        add.setOnAction(e -> editSignature(null));
        Button edit = new Button("Изменить");
        edit.setOnAction(e -> editSelected());
        Button delete = new Button("Удалить");
        delete.getStyleClass().add("danger");
        delete.setOnAction(e -> deleteSelected());
        VBox pane = new VBox(8, new HBox(8, add, edit, delete), signatures);
        VBox.setVgrow(signatures, Priority.ALWAYS);
        pane.setPadding(new Insets(12));
        return pane;
    }

    /** Создаёт текстовый столбец таблицы. */
    private <T> TableColumn<T, String> column(String name, Function<T, String> getter, int width) {
        TableColumn<T, String> col = new TableColumn<>(name);
        col.setCellValueFactory(c -> new ReadOnlyStringWrapper(getter.apply(c.getValue())));
        col.setPrefWidth(width);
        return col;
    }

    /** Обновляет оба списка сигнатур из SQLite. */
    private void reload() throws Exception {
        List<Signature> data = repository.findAll();
        signatures.setItems(FXCollections.observableArrayList(data));
        choices.setItems(FXCollections.observableArrayList(data));
        choices.getSelectionModel().selectAll();
    }

    /** Открывает системное окно выбора папки. */
    private void chooseFolder() {
        DirectoryChooser chooser = new DirectoryChooser();
        chooser.setTitle("Выберите папку");
        File selected = chooser.showDialog(stage);
        if (selected != null) path.setText(selected.getAbsolutePath());
    }

    /** Открывает системное окно выбора файла. */
    private void chooseFile() {
        FileChooser chooser = new FileChooser();
        chooser.setTitle("Выберите файл");
        File selected = chooser.showOpenDialog(stage);
        if (selected != null) path.setText(selected.getAbsolutePath());
    }

    /** Проверяет ввод и запускает поиск в фоновом потоке. */
    private void beginScan() {
        if (active != null) return;
        try {
            if (path.getText().trim().isEmpty()) throw new IllegalArgumentException("Укажите путь поиска.");
            Path root = Paths.get(path.getText().trim());
            List<Signature> selected = new java.util.ArrayList<>(choices.getSelectionModel().getSelectedItems());
            if (selected.isEmpty()) throw new IllegalArgumentException("Выберите хотя бы одну сигнатуру.");
            launchScan(root, selected, recursive.isSelected());
        } catch (Exception ex) { error("Неверные параметры поиска", ex); }
    }

    /** Выполняет обход файлов вне потока интерфейса JavaFX. */
    private void launchScan(Path root, List<Signature> selected, boolean deep) {
        cancellation.set(false);
        results.getItems().clear();
        details.clear();
        setBusy(true);
        LOG.info("Scan started: {}, signatures: {}, recursive: {}", root, selected.size(), deep);
        active = new Task<ScanResult>() {
            /** Запускает сканирование и передаёт данные о ходе поиска в JavaFX. */
            @Override protected ScanResult call() throws Exception {
                return new FileScanner().scan(root, selected, deep, cancellation::get,
                        count -> updateMessage("Проверено файлов: " + count), message -> LOG.warn(message));
            }
        };
        status.textProperty().bind(active.messageProperty());
        active.setOnSucceeded(e -> finishScan(active.getValue()));
        active.setOnFailed(e -> failScan(active.getException()));
        // Поиск останавливается без Task.cancel(), чтобы сохранить найденные результаты.
        Thread worker = new Thread(active, "signature-scan");
        worker.setDaemon(true);
        worker.start();
    }

    /** Показывает результаты полного или прерванного поиска и его статистику. */
    private void finishScan(ScanResult result) {
        status.textProperty().unbind();
        results.setItems(FXCollections.observableArrayList(result.matches()));
        active = null;
        setBusy(false);
        String message = (result.cancelled() ? "Остановлено" : "Завершено") + ": проверено " + result.scanned()
                + ", совпадений " + result.matches().size() + ", ошибок доступа " + result.skipped();
        status.setText(message);
        LOG.info(message);
    }

    /** Восстанавливает элементы управления и показывает ошибку поиска. */
    private void failScan(Throwable ex) {
        status.textProperty().unbind();
        active = null;
        setBusy(false);
        status.setText("Ошибка поиска");
        error("Не удалось выполнить поиск", ex);
    }

    /** Переключает доступность элементов поиска и индикатор работы. */
    private void setBusy(boolean busy) {
        start.setDisable(busy);
        stop.setDisable(!busy);
        export.setDisable(busy || results.getItems().isEmpty());
        progress.setProgress(busy ? ProgressBar.INDETERMINATE_PROGRESS : 0);
    }

    /** Показывает метаданные без открытия и запуска файла. */
    private void showDetails(FoundFile file) {
        details.setText(file == null ? "" : "Путь: " + file.path() + "\nСигнатура: "
                + file.signature().displayHex() + " | смещение: " + file.signature().offset()
                + " | размер: " + file.size() + " байт\nСоздан: " + DATE.format(file.created())
                + " | изменён: " + DATE.format(file.modified()));
    }

    /** Открывает редактор выбранной записи. */
    private void editSelected() {
        Signature selected = signatures.getSelectionModel().getSelectedItem();
        if (selected == null) { info("Выберите сигнатуру в таблице."); return; }
        editSignature(selected);
    }

    /** Открывает форму и не закрывает её при ошибке проверки или сохранения. */
    private void editSignature(Signature original) {
        Dialog<Void> dialog = new Dialog<>();
        dialog.initOwner(stage);
        dialog.setTitle(original == null ? "Новая сигнатура" : "Изменение сигнатуры");
        TextField name = new TextField(original == null ? "" : original.name());
        TextField hex = new TextField(original == null ? "" : original.displayHex());
        TextField offset = new TextField(original == null ? "0" : Integer.toString(original.offset()));
        VBox content = new VBox(8, new Label("Название"), name, new Label("HEX-байты"), hex,
                new Label("Смещение"), offset);
        content.setPrefWidth(390);
        dialog.getDialogPane().setContent(content);
        dialog.getDialogPane().getStylesheets().add(getClass().getResource("/scanner.css").toExternalForm());
        ButtonType save = new ButtonType("Сохранить", ButtonBar.ButtonData.OK_DONE);
        dialog.getDialogPane().getButtonTypes().addAll(save, new ButtonType("Отмена", ButtonBar.ButtonData.CANCEL_CLOSE));
        dialog.getDialogPane().lookupButton(save).getStyleClass().add("primary");
        dialog.getDialogPane().lookupButton(save).addEventFilter(javafx.event.ActionEvent.ACTION, e -> {
            try {
                Signature value = new Signature(original == null ? 0 : original.id(), name.getText(),
                        Integer.parseInt(offset.getText().trim()), hex.getText());
                if (original == null) repository.add(value); else repository.update(value);
                reload();
                LOG.info("Signature saved: {}", value.name());
            } catch (Exception ex) { e.consume(); error("Не удалось сохранить сигнатуру", ex); }
        });
        dialog.showAndWait();
    }

    /** Запрашивает подтверждение и удаляет сигнатуру из базы. */
    private void deleteSelected() {
        Signature selected = signatures.getSelectionModel().getSelectedItem();
        if (selected == null) { info("Выберите сигнатуру в таблице."); return; }
        ButtonType yes = new ButtonType("Да", ButtonBar.ButtonData.OK_DONE);
        ButtonType no = new ButtonType("Нет", ButtonBar.ButtonData.CANCEL_CLOSE);

        Alert confirm = new Alert(Alert.AlertType.CONFIRMATION);
        confirm.initOwner(stage);
        confirm.setTitle("Подтверждение удаления");
        confirm.setHeaderText("Удаление сигнатуры");
        confirm.setContentText("Удалить «" + selected.name() + "»?");
        confirm.getButtonTypes().setAll(yes, no);
        if (confirm.showAndWait().orElse(no) != yes) return;
        try { repository.delete(selected.id()); reload(); LOG.info("Signature deleted: {}", selected.name()); }
        catch (Exception ex) { error("Не удалось удалить сигнатуру", ex); }
    }

    /** Сохраняет результаты в CSV с кодировкой UTF-8 и BOM для табличных редакторов. */
    private void exportCsv() {
        FileChooser chooser = new FileChooser();
        chooser.setInitialFileName("scan-results.csv");
        chooser.getExtensionFilters().add(new FileChooser.ExtensionFilter("CSV", "*.csv"));
        File target = chooser.showSaveDialog(stage);
        if (target == null) return;
        try (BufferedWriter writer = Files.newBufferedWriter(target.toPath(), StandardCharsets.UTF_8)) {
            writer.write("\uFEFFИмя;Тип;Путь;Размер;Создан;Изменён\n");
            for (FoundFile f : results.getItems()) {
                writer.write(java.util.Arrays.asList(f.name(), f.signature().name(), f.path().toString(), Long.toString(f.size()),
                        DATE.format(f.created()), DATE.format(f.modified())).stream()
                        .map(ScannerApplication::csv).collect(Collectors.joining(";")));
                writer.newLine();
            }
            LOG.info("Exported to {}", target);
            info("Результаты сохранены.");
        } catch (Exception ex) { error("Не удалось экспортировать результаты", ex); }
    }

    /** Экранирует значения CSV, включая возможные формулы таблиц. */
    private static String csv(String value) {
        if (!value.isEmpty() && "=+-@\t\r".indexOf(value.charAt(0)) >= 0) value = "'" + value;
        return "\"" + value.replace("\"", "\"\"") + "\"";
    }

    /** Записывает ошибку в журнал и показывает её без закрытия окна. */
    private void error(String title, Throwable ex) {
        LOG.error(title, ex);
        Alert alert = new Alert(Alert.AlertType.ERROR, ex.getMessage() == null ? ex.toString() : ex.getMessage());
        if (stage != null && stage.isShowing()) alert.initOwner(stage);
        alert.setTitle("Ошибка");
        alert.setHeaderText(title);
        alert.showAndWait();
    }

    /** Показывает информационное сообщение. */
    private void info(String message) {
        Alert alert = new Alert(Alert.AlertType.INFORMATION, message);
        alert.initOwner(stage);
        alert.setTitle("Сообщение");
        alert.setHeaderText(null);
        alert.showAndWait();
    }

    /** Запрашивает остановку поиска при закрытии окна. */
    @Override public void stop() { cancellation.set(true); LOG.info("Application closed"); }
}
