package display

import detection.model.resized
import java.awt.*
import java.io.File
import javax.imageio.ImageIO
import javax.swing.*

/** Bildliste mit verkleinert dekodierten Vorschaubildern und dem Quellordner zur Unterscheidung gleicher Namen. */
internal class PhotoGallery(private val root: File, files: List<File>) : JList<File>(DefaultListModel<File>().apply { addAll(files) }) {
    private val icons = mutableMapOf<File, Icon>()
    private val loader = object : SwingWorker<Unit, Pair<File, Icon>>() {
        override fun doInBackground() {
            for (file in files) {
                if (isCancelled) return
                val icon = runCatching { thumbnail(file) }.getOrNull() ?: continue
                publish(file to icon)
            }
        }
        override fun process(chunks: List<Pair<File, Icon>>) { icons.putAll(chunks); repaint() }
    }
    init {
        selectionMode = ListSelectionModel.SINGLE_SELECTION
        fixedCellHeight = 56
        fixedCellWidth = 210
        cellRenderer = ListCellRenderer { _, file, _, selected, _ ->
            val bg = if (selected) selectionBackground else background
            val fg = if (selected) selectionForeground else foreground
            JPanel(BorderLayout(8, 0)).apply {
                background = bg
                border = BorderFactory.createEmptyBorder(3, 5, 3, 5)
                add(JLabel(icons[file]).apply { preferredSize = Dimension(56,46) }, BorderLayout.WEST)
                add(JPanel(GridLayout(2,1)).apply {
                    isOpaque = false
                    add(JLabel(file.name).apply { foreground = fg })
                    add(JLabel(folder(file)).apply { font = font.deriveFont(10f); foreground = fg })
                })
                toolTipText = file.path
            }
        }
        loader.execute()
    }

    private fun folder(file: File): String =
        if (file.toPath().startsWith(root.toPath())) file.relativeTo(root).parent ?: root.name else file.parent.orEmpty()

    fun addFile(file: File) {
        val files = model as DefaultListModel<File>
        if (!files.contains(file)) files.addElement(file)
        setSelectedValue(file, true)
    }

    fun stopLoading() { loader.cancel(true) }
}

private fun thumbnail(file: File): Icon? = ImageIO.createImageInputStream(file)?.use { stream ->
    val reader = ImageIO.getImageReaders(stream).asSequence().firstOrNull() ?: return@use null
    try {
        reader.input = stream
        val step = (maxOf(reader.getWidth(0), reader.getHeight(0)) / 80).coerceAtLeast(1)
        val options = reader.defaultReadParam.apply { setSourceSubsampling(step, step, 0, 0) }
        ImageIcon(resized(orient(file, reader.read(0, options)), 50))
    } finally { reader.dispose() }
}
