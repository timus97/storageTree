import javax.swing.*;
import javax.swing.table.DefaultTableModel;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.ActionListener;
import java.io.File;
import java.io.IOException;
import java.nio.file.*;
import java.nio.file.attribute.BasicFileAttributes;
import java.util.*;
import java.util.concurrent.*;
import java.util.concurrent.atomic.AtomicLong;
import java.nio.file.FileStore;
import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

class DirectoryNode {
    private final Path path;
    private final String name;
    private long size;
    private long allocatedSize;
    private int fileCount;
    private int folderCount;
    private long lastModified;
    private String type;
    private boolean childrenLoaded;
    private java.util.List<DirectoryNode> children;
    private int level;

    DirectoryNode(Path path, String name, long size, long allocatedSize, int fileCount, int folderCount, long lastModified, String type, boolean childrenLoaded, int level) {
        this.path = path;
        this.name = name;
        this.size = size;
        this.allocatedSize = allocatedSize;
        this.fileCount = fileCount;
        this.folderCount = folderCount;
        this.lastModified = lastModified;
        this.type = type;
        this.childrenLoaded = childrenLoaded;
        this.children = childrenLoaded ? new java.util.ArrayList<>() : null;
        this.level = level;
    }

    // Getters
    public Path getPath() { return path; }
    public String getName() { return name; }
    public long getSize() { return size; }
    public long getAllocatedSize() { return allocatedSize; }
    public int getFileCount() { return fileCount; }
    public int getFolderCount() { return folderCount; }
    public long getLastModified() { return lastModified; }
    public String getType() { return type; }
    public boolean isChildrenLoaded() { return childrenLoaded; }
    public java.util.List<DirectoryNode> getChildren() { return children; }
    public int getLevel() { return level; }

    // Setters
    public void setSize(long size) { this.size = size; }
    public void setAllocatedSize(long allocatedSize) { this.allocatedSize = allocatedSize; }
    public void setFileCount(int fileCount) { this.fileCount = fileCount; }
    public void setFolderCount(int folderCount) { this.folderCount = folderCount; }
    public void setLastModified(long lastModified) { this.lastModified = lastModified; }
    public void setType(String type) { this.type = type; }
    public void setChildrenLoaded(boolean childrenLoaded) { this.childrenLoaded = childrenLoaded; }
    public void setChildren(java.util.List<DirectoryNode> children) { this.children = children; }
    public void setLevel(int level) { this.level = level; }
}

class Stats {
    long size;
    int files;
    int folders;
    long lastModified;
}

class SizeCalculator extends RecursiveTask<Stats> {
    private final Path path;

    SizeCalculator(Path path) {
        this.path = path;
    }

    @Override
    protected Stats compute() {
        Stats stats = new Stats();
        try {
            Files.walkFileTree(path, EnumSet.noneOf(FileVisitOption.class), Integer.MAX_VALUE, new SimpleFileVisitor<Path>() {
                @Override
                public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                    if (Files.isSameFile(file, path)) {
                        stats.lastModified = attrs.lastModifiedTime().toMillis();
                    } else if (attrs.isRegularFile()) {
                        stats.size += attrs.size();
                        stats.files++;
                    } else if (attrs.isDirectory()) {
                        stats.folders++;
                    }
                    return FileVisitResult.CONTINUE;
                }

                @Override
                public FileVisitResult visitFileFailed(Path file, IOException exc) throws IOException {
                    if (exc instanceof AccessDeniedException) {
                        return FileVisitResult.SKIP_SUBTREE;
                    }
                    return FileVisitResult.CONTINUE;
                }
            });
        } catch (IOException e) {
            // Skip
        }
        return stats;
    }
}

public class FileScannerApp extends JFrame {
    private JComboBox<File> drivesCombo;
    private JTable table;
    private DefaultTableModel model;
    private JButton scanButton;
    private JButton backButton;
    private JProgressBar progressBar;
    private JProgressBar driveBar;
    private JLabel driveInfoLabel;
    private Path currentPath;
    private Path drivePath;
    private java.util.Map<Path, java.util.List<DirectoryNode>> scanCache = new java.util.HashMap<>();
    private TreemapPanel treemapPanel;

    public FileScannerApp() {
        setTitle("Drive Space Analyzer");
        setSize(800, 600);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        JPanel topPanel = new JPanel(new BorderLayout());
        JPanel inputPanel = new JPanel(new FlowLayout());
        inputPanel.add(new JLabel("Select Drive:"));
        drivesCombo = new JComboBox<>();
        File[] roots = File.listRoots();
        for (File root : roots) {
            drivesCombo.addItem(root);
        }
        inputPanel.add(drivesCombo);

        scanButton = new JButton("Scan Drive");
        scanButton.addActionListener(new ScanListener());
        inputPanel.add(scanButton);

        backButton = new JButton("Back");
        backButton.addActionListener(new BackListener());
        backButton.setEnabled(false);
        inputPanel.add(backButton);

        topPanel.add(inputPanel, BorderLayout.NORTH);

        driveInfoLabel = new JLabel("Select a drive and scan.");
        topPanel.add(driveInfoLabel, BorderLayout.CENTER);

        driveBar = new JProgressBar(0, 100);
        driveBar.setStringPainted(true);
        driveBar.setVisible(false);
        topPanel.add(driveBar, BorderLayout.SOUTH);

        add(topPanel, BorderLayout.NORTH);

        model = new DefaultTableModel(new String[]{"Name", "Size", "Allocated Size", "% of Parent", "File Count", "Folder Count", "Last Modified", "Type"}, 0);
        table = new JTable(model);
        table.setAutoCreateRowSorter(true);
        table.setAutoResizeMode(JTable.AUTO_RESIZE_OFF);
        table.addMouseListener(new TableMouseListener());
        treemapPanel = new TreemapPanel();
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, new JScrollPane(table), new JScrollPane(treemapPanel));
        splitPane.setResizeWeight(0.5);
        add(splitPane, BorderLayout.CENTER);

        progressBar = new JProgressBar();
        progressBar.setIndeterminate(true);
        progressBar.setVisible(false);
        add(progressBar, BorderLayout.SOUTH);

        setVisible(true);
    }

    private class BackListener implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent e) {
            if (currentPath != null && !currentPath.equals(drivePath)) {
                currentPath = currentPath.getParent();
                if (currentPath == null) currentPath = drivePath;
                scanCurrentPath();
            }
        }
    }

    private class ScanListener implements ActionListener {
        @Override
        public void actionPerformed(ActionEvent e) {
            File selectedDrive = (File) drivesCombo.getSelectedItem();
            if (selectedDrive == null) {
                JOptionPane.showMessageDialog(FileScannerApp.this, "No drive selected.");
                return;
            }
            drivePath = selectedDrive.toPath();
            currentPath = drivePath;
            scanCache.clear(); // Clear cache for new drive
            updateDriveInfo(selectedDrive);
            scanCurrentPath();
        }
    }

    private void updateDriveInfo(File drive) {
        try {
            FileStore fs = Files.getFileStore(drive.toPath());
            long total = fs.getTotalSpace();
            long free = fs.getUsableSpace();
            long used = total - free;
            double usedPercent = (double) used / total * 100;
            driveInfoLabel.setText(String.format("Total: %.2f GB, Used: %.2f GB, Free: %.2f GB", total / 1024.0 / 1024 / 1024, used / 1024.0 / 1024 / 1024, free / 1024.0 / 1024 / 1024));
            driveBar.setValue((int) usedPercent);
            driveBar.setString(String.format("%.1f%% used", usedPercent));
            driveBar.setVisible(true);
        } catch (IOException e) {
            driveInfoLabel.setText("Unable to get drive info.");
        }
    }

    private void scanCurrentPath() {
        if (scanCache.containsKey(currentPath)) {
            model.setRowCount(0);
            backButton.setEnabled(currentPath != null && !currentPath.equals(drivePath));
            java.util.List<DirectoryNode> nodes = scanCache.get(currentPath);
            long parentSize = nodes.stream().mapToLong(DirectoryNode::getSize).sum();
            for (DirectoryNode node : nodes) {
                String indentedName = "  ".repeat(node.getLevel()) + node.getName();
                String sizeStr = String.format("%.2f MB", node.getSize() / 1024.0 / 1024);
                String allocSizeStr = String.format("%.2f MB", node.getAllocatedSize() / 1024.0 / 1024);
                double percent = parentSize > 0 ? (double) node.getSize() / parentSize * 100 : 0;
                String percentStr = String.format("%.2f%%", percent);
                String lastModStr = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(node.getLastModified()));
                model.addRow(new Object[]{indentedName, sizeStr, allocSizeStr, percentStr, node.getFileCount(), node.getFolderCount(), lastModStr, node.getType()});
            }
            treemapPanel.setNodes(new java.util.ArrayList<>(nodes));
            return;
        }

        progressBar.setVisible(true);
        model.setRowCount(0);
        backButton.setEnabled(currentPath != null && !currentPath.equals(drivePath));
        SwingWorker<Void, DirectoryNode> worker = new SwingWorker<Void, DirectoryNode>() {
            @Override
            protected Void doInBackground() throws Exception {
                File currentDir = currentPath.toFile();
                File[] items = currentDir.listFiles();
                if (items != null) {
                    ForkJoinPool pool = new ForkJoinPool();
                    java.util.List<DirectoryNode> results = new java.util.ArrayList<>();
                    java.util.List<CompletableFuture<DirectoryNode>> futures = new java.util.ArrayList<>();
                    int currentLevel = currentPath.equals(drivePath) ? 0 : 1; // Adjust level
                    for (File item : items) {
                        if (currentPath.equals(drivePath) && !item.isDirectory()) continue; // At root, only folders
                        CompletableFuture<DirectoryNode> future = CompletableFuture.supplyAsync(() -> {
                            Path itemPath = item.toPath();
                            long lastMod = item.lastModified();
                            long allocSize = item.length(); // Placeholder for allocated
                            if (item.isDirectory()) {
                                Stats stats = pool.invoke(new SizeCalculator(itemPath));
                                lastMod = stats.lastModified;
                                allocSize = stats.size; // Placeholder
                                String type = "Folder (" + categorize(item.getName()) + ")";
                                return new DirectoryNode(itemPath, item.getName(), stats.size, allocSize, stats.files, stats.folders, lastMod, type, false, currentLevel);
                            } else {
                                String type = "File";
                                return new DirectoryNode(itemPath, item.getName(), item.length(), allocSize, 1, 0, lastMod, type, true, currentLevel);
                            }
                        }, pool);
                        futures.add(future);
                    }
                    // Wait for all and collect
                    for (CompletableFuture<DirectoryNode> f : futures) {
                        try {
                            DirectoryNode node = f.get();
                            results.add(node);
                            publish(node); // Publish as completed
                        } catch (Exception e) {
                            // Skip item
                        }
                    }
                    scanCache.put(currentPath, results);
                    pool.shutdown();
                }
                return null;
            }

            @Override
            protected void process(java.util.List<DirectoryNode> chunks) {
                long parentSize = chunks.stream().mapToLong(DirectoryNode::getSize).sum();
                for (DirectoryNode node : chunks) {
                    String indentedName = "  ".repeat(node.getLevel()) + node.getName();
                    String sizeStr = String.format("%.2f MB", node.getSize() / 1024.0 / 1024);
                    String allocSizeStr = String.format("%.2f MB", node.getAllocatedSize() / 1024.0 / 1024);
                    double percent = parentSize > 0 ? (double) node.getSize() / parentSize * 100 : 0;
                    String percentStr = String.format("%.2f%%", percent);
                    String lastModStr = new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm").format(new java.util.Date(node.getLastModified()));
                    model.addRow(new Object[]{indentedName, sizeStr, allocSizeStr, percentStr, node.getFileCount(), node.getFolderCount(), lastModStr, node.getType()});
                }
                treemapPanel.setNodes(new java.util.ArrayList<>(chunks));
            }

            @Override
            protected void done() {
                progressBar.setVisible(false);
                try {
                    get();
                } catch (Exception ex) {
                    JOptionPane.showMessageDialog(FileScannerApp.this, "Error: " + ex.getMessage());
                }
            }
        };
        worker.execute();
    }



    private class TableMouseListener extends java.awt.event.MouseAdapter {
        @Override
        public void mouseClicked(java.awt.event.MouseEvent e) {
            if (e.getClickCount() == 2) { // Double-click
                int row = table.getSelectedRow();
                if (row >= 0) {
                    String name = (String) model.getValueAt(row, 0);
                    Path newPath = currentPath.resolve(name);
                    if (Files.isDirectory(newPath)) {
                        currentPath = newPath;
                        scanCurrentPath();
                    }
                }
            }
        }
    }

    private String categorize(String name) {
        String lower = name.toLowerCase();
        if (lower.contains("program") || lower.contains("app")) return "Software";
        if (lower.contains("user") || lower.contains("home") || lower.contains("documents") || lower.contains("pictures") || lower.contains("music") || lower.contains("videos")) return "Personal";
        if (lower.contains("windows") || lower.contains("system")) return "System";
        if (lower.contains("temp") || lower.contains("cache")) return "Temporary";
        return "Other";
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new FileScannerApp());
    }
}

class TreemapPanel extends JPanel {
    private java.util.List<DirectoryNode> nodes = new java.util.ArrayList<>();
    private DirectoryNode selectedNode;

    public void setNodes(java.util.List<DirectoryNode> nodes) {
        this.nodes = nodes;
        repaint();
    }

    public void setSelectedNode(DirectoryNode node) {
        this.selectedNode = node;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics g) {
        super.paintComponent(g);
        if (nodes.isEmpty()) return;

        drawTreemap(g, nodes, 0, 0, getWidth(), getHeight());
    }

    private void drawTreemap(Graphics g, java.util.List<DirectoryNode> items, int x, int y, int w, int h) {
        if (items.isEmpty() || w <= 0 || h <= 0) return;

        long total = items.stream().mapToLong(DirectoryNode::getSize).sum();
        if (total == 0) return;

        // Simple proportional layout
        int currentX = x;
        int currentY = y;
        boolean horizontal = w > h;
        for (DirectoryNode node : items) {
            long size = node.getSize();
            int rectW, rectH;
            if (horizontal) {
                rectW = (int) ((double) size / total * w);
                rectH = h;
            } else {
                rectW = w;
                rectH = (int) ((double) size / total * h);
            }

            Color color = getColor(node);
            g.setColor(color);
            g.fillRect(currentX, currentY, rectW, rectH);
            g.setColor(Color.BLACK);
            g.drawRect(currentX, currentY, rectW, rectH);

            if (horizontal) {
                currentX += rectW;
            } else {
                currentY += rectH;
            }
        }
    }

    private Color getColor(DirectoryNode node) {
        if (node.getPath().toFile().isDirectory()) {
            return Color.BLUE;
        } else {
            String name = node.getName().toLowerCase();
            if (name.endsWith(".txt")) return Color.GREEN;
            if (name.endsWith(".jpg") || name.endsWith(".png")) return Color.RED;
            return Color.GRAY;
        }
    }

    @Override
    public String getToolTipText(MouseEvent e) {
        // Find which rectangle
        // For simplicity, return for the panel
        return "Treemap view";
    }
}