package com.muqoe.rapycharm.files

import com.intellij.openapi.Disposable
import com.intellij.openapi.fileEditor.FileEditorManager
import com.intellij.openapi.ide.CopyPasteManager
import com.intellij.openapi.project.Project
import com.intellij.openapi.util.Disposer
import com.intellij.openapi.vfs.LocalFileSystem
import com.intellij.ui.components.JBLabel
import com.intellij.ui.components.JBPanel
import com.intellij.ui.components.JBScrollPane
import com.intellij.ui.treeStructure.Tree
import com.muqoe.rapycharm.RaBundle
import java.awt.BorderLayout
import java.awt.event.MouseAdapter
import java.awt.event.MouseEvent
import java.awt.datatransfer.StringSelection
import java.io.File
import javax.swing.BorderFactory
import javax.swing.JButton
import javax.swing.JComponent
import javax.swing.JMenuItem
import javax.swing.JPopupMenu
import javax.swing.SwingUtilities
import javax.swing.tree.DefaultMutableTreeNode
import javax.swing.tree.DefaultTreeModel
import javax.swing.tree.TreePath

class OmcNavigatorPanel(private val project: Project) : Disposable {

    private val root = JBPanel<JBPanel<*>>(BorderLayout())
    private val tree = Tree(DefaultTreeModel(DefaultMutableTreeNode("(empty)")))
    private val placeholder = JBLabel(RaBundle["files.placeholder"])
    private val refreshButton = JButton("Refresh")
    private val center = JBPanel<JBPanel<*>>(BorderLayout())

    val component: JComponent
        get() = root

    init {
        Disposer.register(project, this)

        val toolbar = JBPanel<JBPanel<*>>(BorderLayout()).apply {
            border = BorderFactory.createEmptyBorder(4, 4, 4, 4)
            add(refreshButton, BorderLayout.EAST)
        }
        root.add(toolbar, BorderLayout.NORTH)
        root.add(center, BorderLayout.CENTER)

        tree.isRootVisible = true
        tree.showsRootHandles = true
        tree.addMouseListener(treeMouseListener())

        refreshButton.addActionListener { refresh() }
        refresh()
    }

    private fun refresh() {
        val base = project.basePath ?: return
        val raDir = File(base, ".omc/ra")
        center.removeAll()
        if (!raDir.isDirectory) {
            center.add(placeholder, BorderLayout.CENTER)
        } else {
            val rootNode = DefaultMutableTreeNode(FileNode(raDir, isDir = true))
            populate(rootNode, raDir)
            tree.model = DefaultTreeModel(rootNode)
            center.add(JBScrollPane(tree), BorderLayout.CENTER)
        }
        center.revalidate()
        center.repaint()
    }

    private fun populate(node: DefaultMutableTreeNode, dir: File) {
        val children = dir.listFiles()
            ?.filter { it.name !in SKIP }
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?: return
        for (child in children) {
            val childNode = DefaultMutableTreeNode(FileNode(child, child.isDirectory))
            node.add(childNode)
            if (child.isDirectory) populate(childNode, child)
        }
    }

    private fun treeMouseListener(): MouseAdapter = object : MouseAdapter() {
        override fun mouseClicked(e: MouseEvent) {
            val path = tree.getPathForLocation(e.x, e.y) ?: return
            tree.selectionPath = path
            if (e.clickCount == 2 && SwingUtilities.isLeftMouseButton(e)) {
                val file = nodeFile(path) ?: return
                openFile(file)
            }
        }

        override fun mousePressed(e: MouseEvent) {
            if (e.isPopupTrigger) showPopup(e)
        }

        override fun mouseReleased(e: MouseEvent) {
            if (e.isPopupTrigger) showPopup(e)
        }
    }

    private fun showPopup(e: MouseEvent) {
        val path = tree.getPathForLocation(e.x, e.y) ?: return
        tree.selectionPath = path
        val file = nodeFile(path) ?: return
        val menu = JPopupMenu()
        menu.add(JMenuItem("Open").apply { addActionListener { openFile(file) } })
        menu.add(JMenuItem("Copy Path").apply {
            addActionListener { CopyPasteManager.getInstance().setContents(StringSelection(file.absolutePath)) }
        })
        menu.show(e.component, e.x, e.y)
    }

    private fun nodeFile(path: TreePath): File? {
        val node = path.lastPathComponent as? DefaultMutableTreeNode ?: return null
        val payload = node.userObject as? FileNode ?: return null
        return payload.file
    }

    private fun openFile(file: File) {
        if (!file.isFile) return
        val vf = LocalFileSystem.getInstance().findFileByIoFile(file) ?: return
        FileEditorManager.getInstance(project).openFile(vf, true)
    }

    override fun dispose() {
        // No persistent resources
    }

    private data class FileNode(val file: File, val isDir: Boolean) {
        override fun toString(): String = file.name + if (isDir) "/" else ""
    }

    companion object {
        private val SKIP = setOf("node_modules", ".git", "__pycache__")
    }
}
