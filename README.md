# Drive Space Analyzer
A lightweight desktop application for Windows to analyze disk usage on selected drives. It scans all folders on the drive, categorizes them, and shows space used and percentage of total drive memory.

## Features
- Select available drives from a dropdown.
- Top bar shows drive details: total, used, free space (matching Windows Explorer), and a progress bar for usage percentage.
- Split view: Left side tree-style table navigation, right side treemap visualization.
- Tree-style navigation: Double-click folders to drill down, with indented names showing hierarchy.
- Main table with columns: Name (indented), Size, Allocated Size, % of Parent, File Count, Folder Count, Last Modified, Type.
- Columns are sortable and resizable.
- Treemap view: Rectangles sized by disk usage, colored by file type (folders blue, images red, text green, others gray).
- Show tooltips with full path and size on hover (basic implementation).
- Clicking treemap rectangles selects in table (not fully implemented yet).
- Background scanning with progress indicator using ForkJoinPool for parallel size calculations.
- Uses DirectoryNode model to store path, name, size, allocated size, file count, folder count, last modified, type, and children loaded status.
- Folder sizes include entire subtree.
- Uses Java NIO FileStore for accurate drive info.
- Skips inaccessible directories silently.
- Does not follow symbolic links.
- Caches scan results to avoid rescanning.
- Compact and lightweight, no external dependencies.
- Safe: read-only operations.

## Usage
1. Select a drive from the dropdown.
2. Click "Scan Drive" to scan only top-level folders at the root.
3. View drive usage in the top bar.
4. Double-click a folder row to expand it and see its contents (folders and files).
5. Use "Back" to go up a level.
6. Cached results ensure folders are scanned only once per session.
7. Files are listed with their size; folders with total size of contents.

## Package
Download `FileScannerApp.tar.gz` and extract. Run `FileScannerApp.jar` by double-clicking.

## Running
- On Windows, double-click `FileScannerApp.jar` (requires Java installed).
- Alternatively, run `java -jar FileScannerApp.jar` from command line.
