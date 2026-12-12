package ru.signaturescanner;

import javafx.application.Application;
import ru.signaturescanner.ui.ScannerApplication;

/** Отдельная точка входа позволяет запускать немодульное приложение через java -jar. */
public final class Launcher {
    /** Запрещает создание экземпляров класса запуска. */
    private Launcher() { }

    /** Запускает JavaFX. @param args аргументы командной строки */
    public static void main(String[] args) {
        Application.launch(ScannerApplication.class, args);
    }
}
