import javax.imageio.ImageIO;
import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import java.awt.*;
import java.awt.event.ComponentAdapter;
import java.awt.event.ComponentEvent;
import java.awt.geom.AffineTransform;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Set;

/* ===================== BACKEND (logic, no Swing) ===================== */
class ImageManager {
    private static final Set<String> EXT = Set.of("jpg", "jpeg", "png", "gif", "bmp");

    private final List<File> files = new ArrayList<>();
    private int index = -1;
    private BufferedImage current;

    static boolean isImage(File f) {
        String n = f.getName().toLowerCase();
        int dot = n.lastIndexOf('.');
        return f.isFile() && dot > 0 && EXT.contains(n.substring(dot + 1));
    }

    /** Opens the selected image and indexes all images in the same folder. */
    void open(File selected) throws IOException {
        files.clear();
        File[] siblings = selected.getParentFile().listFiles(ImageManager::isImage);
        if (siblings != null) {
            Arrays.sort(siblings, Comparator.comparing(f -> f.getName().toLowerCase()));
            files.addAll(Arrays.asList(siblings));
        }
        index = files.indexOf(selected);
        if (index < 0) { files.add(selected); index = files.size() - 1; }
        load();
    }

    private void load() throws IOException {
        BufferedImage img = ImageIO.read(files.get(index));
        if (img == null) throw new IOException("Unsupported or corrupted image file.");
        current = img;
    }

    boolean hasImage()            { return current != null; }
    BufferedImage getCurrent()    { return current; }
    File getCurrentFile()         { return files.get(index); }
    int getIndex()                { return index + 1; }
    int getCount()                { return files.size(); }

    void next() throws IOException     { index = (index + 1) % files.size(); load(); }
    void previous() throws IOException { index = (index - 1 + files.size()) % files.size(); load(); }

    /** Rotates the current image 90 degrees clockwise. */
    void rotateClockwise() {
        int w = current.getWidth(), h = current.getHeight();
        BufferedImage out = new BufferedImage(h, w, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = out.createGraphics();
        AffineTransform t = new AffineTransform();
        t.translate(h, 0);
        t.rotate(Math.PI / 2);
        g.drawImage(current, t, null);
        g.dispose();
        current = out;
    }
}

/* ===================== FRONTEND (Swing GUI) ===================== */
public class ImageViewerApp extends JFrame {
    private final ImageManager manager = new ImageManager();
    private final JLabel imageLabel = new JLabel("Click 'Open' to select an image", SwingConstants.CENTER);
    private final JScrollPane scrollPane = new JScrollPane(imageLabel);
    private final JLabel status = new JLabel(" No image loaded");
    private final JFileChooser chooser = new JFileChooser();

    private double zoom = 1.0;
    private boolean fitMode = true;

    public ImageViewerApp() {
        super("Image Viewer");
        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(900, 650);
        setLocationRelativeTo(null);

        chooser.setFileFilter(new FileNameExtensionFilter(
                "Image files (jpg, jpeg, png, gif, bmp)", "jpg", "jpeg", "png", "gif", "bmp"));

        imageLabel.setFont(imageLabel.getFont().deriveFont(16f));
        scrollPane.getViewport().setBackground(new Color(40, 40, 40));
        imageLabel.setForeground(Color.LIGHT_GRAY);
        status.setBorder(BorderFactory.createEmptyBorder(4, 8, 4, 8));

        add(buildToolBar(), BorderLayout.NORTH);
        add(scrollPane, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);
        setJMenuBar(buildMenuBar());

        // Re-fit image when the window is resized
        scrollPane.addComponentListener(new ComponentAdapter() {
            @Override public void componentResized(ComponentEvent e) { if (fitMode) render(); }
        });
    }

    private JToolBar buildToolBar() {
        JToolBar bar = new JToolBar();
        bar.setFloatable(false);
        bar.add(button("Open", e -> openImage()));
        bar.addSeparator();
        bar.add(button("< Prev", e -> navigate(false)));
        bar.add(button("Next >", e -> navigate(true)));
        bar.addSeparator();
        bar.add(button("Zoom +", e -> zoomBy(1.25)));
        bar.add(button("Zoom -", e -> zoomBy(0.8)));
        bar.add(button("Fit", e -> { fitMode = true; render(); }));
        bar.add(button("100%", e -> { fitMode = false; zoom = 1.0; render(); }));
        bar.addSeparator();
        bar.add(button("Rotate", e -> { if (manager.hasImage()) { manager.rotateClockwise(); render(); } }));
        return bar;
    }

    private JMenuBar buildMenuBar() {
        JMenu file = new JMenu("File");
        JMenuItem open = new JMenuItem("Open...");
        open.setAccelerator(KeyStroke.getKeyStroke("control O"));
        open.addActionListener(e -> openImage());
        JMenuItem exit = new JMenuItem("Exit");
        exit.addActionListener(e -> System.exit(0));
        file.add(open);
        file.addSeparator();
        file.add(exit);
        JMenuBar mb = new JMenuBar();
        mb.add(file);
        return mb;
    }

    private JButton button(String text, java.awt.event.ActionListener l) {
        JButton b = new JButton(text);
        b.addActionListener(l);
        b.setFocusable(false);
        return b;
    }

    private void openImage() {
        if (chooser.showOpenDialog(this) != JFileChooser.APPROVE_OPTION) return;
        try {
            manager.open(chooser.getSelectedFile());
            fitMode = true;
            render();
        } catch (IOException ex) {
            showError(ex.getMessage());
        }
    }

    private void navigate(boolean forward) {
        if (!manager.hasImage()) return;
        try {
            if (forward) manager.next(); else manager.previous();
            render();
        } catch (IOException ex) {
            showError(ex.getMessage());
        }
    }

    private void zoomBy(double factor) {
        if (!manager.hasImage()) return;
        if (fitMode) zoom = currentFitScale();
        fitMode = false;
        zoom = Math.max(0.05, Math.min(zoom * factor, 10.0));
        render();
    }

    private double currentFitScale() {
        BufferedImage img = manager.getCurrent();
        Dimension view = scrollPane.getViewport().getSize();
        double s = Math.min((double) view.width / img.getWidth(), (double) view.height / img.getHeight());
        return Math.min(s, 1.0); // do not enlarge small images in fit mode
    }

    private void render() {
        if (!manager.hasImage()) return;
        BufferedImage img = manager.getCurrent();
        double scale = fitMode ? currentFitScale() : zoom;
        int w = Math.max(1, (int) (img.getWidth() * scale));
        int h = Math.max(1, (int) (img.getHeight() * scale));

        BufferedImage scaled = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g = scaled.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
        g.drawImage(img, 0, 0, w, h, null);
        g.dispose();

        imageLabel.setText(null);
        imageLabel.setIcon(new ImageIcon(scaled));
        imageLabel.revalidate();

        File f = manager.getCurrentFile();
        status.setText(String.format(" %s  |  %d x %d px  |  Zoom: %d%%  |  Image %d of %d",
                f.getName(), img.getWidth(), img.getHeight(), Math.round(scale * 100),
                manager.getIndex(), manager.getCount()));
        setTitle("Image Viewer - " + f.getName());
    }

    private void showError(String msg) {
        JOptionPane.showMessageDialog(this, msg, "Error", JOptionPane.ERROR_MESSAGE);
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ImageViewerApp().setVisible(true));
    }
}
