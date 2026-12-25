import edu.timetable.ui.Launcher;
import javafx.application.Platform;
import javafx.collections.ListChangeListener;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.TabPane;
import javafx.scene.image.PixelReader;
import javafx.scene.image.WritableImage;
import javafx.stage.Window;

import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

/**
 * Does the desktop app really open and work on this computer? Starts it from the jar with the
 * sample department, presses "Generate timetable", and saves a picture of the timetable it
 * opens. The release workflow runs it on Windows, Linux and macOS before publishing the jar:
 *
 * <pre>
 *   java -Duser.home=SCRATCH_FOLDER -cp slotwise.jar scripts/DesktopCheck.java picture.png
 * </pre>
 *
 * Add {@code -Dhidden=true} to keep the window invisible, and give it a scratch home folder so
 * that it does not use your own database.
 */
public class DesktopCheck {
    private static final int GENERATE = 4, TIMETABLE = 5; // positions of the tabs

    public static void main(String[] args) throws Exception {
        Thread check = new Thread(() -> {
            try {
                String status = generateATimetable(new File(args[0]));
                System.out.println(System.getProperty("os.name") + " " + System.getProperty("os.arch") + ": " + status);
                Runtime.getRuntime().halt(status.startsWith("All hard constraints satisfied") ? 0 : 1);
            } catch (Throwable e) {
                e.printStackTrace();
                Runtime.getRuntime().halt(1);
            }
        }, "desktop-check");
        check.setDaemon(true);
        check.start();
        Launcher.main(new String[]{"--embedded", "--sample"});
    }

    /** Drives the app like a user would and returns what its status line says about the new timetable. */
    private static String generateATimetable(File picture) throws Exception {
        if (Boolean.getBoolean("hidden")) hideWindows();
        Scene scene = waitFor("the window", () -> {
            for (Window w : Window.getWindows())
                if (w.getScene() != null && w.getScene().lookup(".tab-pane") != null) return w.getScene();
            return null;
        });
        TabPane tabs = (TabPane) scene.lookup(".tab-pane");
        inApp(() -> {
            tabs.getSelectionModel().select(GENERATE);
            return null;
        });
        waitFor("the Generate button", () -> {
            for (Node n : scene.getRoot().lookupAll(".button")) {
                if (n instanceof Button b && "Generate timetable".equals(b.getText())) {
                    b.fire();
                    return b;
                }
            }
            return null;
        });
        waitFor("the timetable", () -> tabs.getSelectionModel().getSelectedIndex() == TIMETABLE ? tabs : null);
        String status = waitFor("the status line", () -> {
            for (Node n : ((Parent) tabs.getSelectionModel().getSelectedItem().getContent()).lookupAll(".label"))
                if (n instanceof Label l && l.getText() != null && l.getText().contains("meetings placed")) return l.getText();
            return null;
        });
        Thread.sleep(500); // let the new page be drawn
        save(inApp(() -> scene.snapshot(null)), picture);
        return status;
    }

    private static void hideWindows() throws Exception {
        waitFor("JavaFX", () -> {
            Window.getWindows().addListener((ListChangeListener<Window>) c -> {
                while (c.next()) c.getAddedSubList().forEach(w -> w.setOpacity(0));
            });
            Window.getWindows().forEach(w -> w.setOpacity(0));
            return true;
        });
    }

    /** Asks again and again, for up to a minute, until there is an answer. */
    private static <T> T waitFor(String what, Callable<T> question) throws Exception {
        for (int i = 0; i < 600; i++) {
            try {
                T answer = inApp(question);
                if (answer != null) return answer;
            } catch (IllegalStateException e) {
                // JavaFX has not started yet
            }
            Thread.sleep(100);
        }
        throw new IllegalStateException("Waited a minute for " + what);
    }

    private static <T> T inApp(Callable<T> work) throws Exception {
        FutureTask<T> task = new FutureTask<>(work);
        Platform.runLater(task);
        return task.get(30, TimeUnit.SECONDS);
    }

    private static void save(WritableImage image, File file) throws Exception {
        int width = (int) image.getWidth(), height = (int) image.getHeight();
        BufferedImage out = new BufferedImage(width, height, BufferedImage.TYPE_INT_RGB);
        PixelReader pixels = image.getPixelReader();
        for (int y = 0; y < height; y++) for (int x = 0; x < width; x++) out.setRGB(x, y, pixels.getArgb(x, y));
        ImageIO.write(out, "png", file);
    }
}
