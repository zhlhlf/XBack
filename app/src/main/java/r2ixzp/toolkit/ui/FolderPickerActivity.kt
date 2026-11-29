package r2ixzp.toolkit.ui

import android.os.Bundle
import android.view.Menu
import android.view.MenuItem
import android.view.ViewGroup
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.DividerItemDecoration
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import r2ixzp.toolkit.Logger
import r2ixzp.toolkit.Prefs
import r2ixzp.toolkit.R
import r2ixzp.toolkit.Root

/** 原版「请选择文件夹」页：浏览目录、新建文件夹、确定选择 */
class FolderPickerActivity : AppCompatActivity() {

    private lateinit var pathView: EditText
    private val items = mutableListOf<String>()
    private lateinit var adapter: FolderAdapter

    private fun currentPath(): String = pathView.text.toString().trim().ifEmpty { "/" }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_folder_picker)
        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        title = "请选择文件夹"

        pathView = findViewById(R.id.path)
        pathView.setText(Prefs.backupHome)

        val list = findViewById<RecyclerView>(R.id.list)
        adapter = FolderAdapter(items) { name ->
            val cur = currentPath()
            val next = if (name == "..") {
                cur.trimEnd('/').substringBeforeLast('/').ifEmpty { "/" }
            } else {
                cur.trimEnd('/') + "/" + name
            }
            pathView.setText(next)
            load()
        }
        list.layoutManager = LinearLayoutManager(this)
        list.addItemDecoration(DividerItemDecoration(this, RecyclerView.VERTICAL))
        list.adapter = adapter

        findViewById<android.widget.Button>(R.id.btnCancel).setOnClickListener { finish() }
        findViewById<android.widget.Button>(R.id.btnOk).setOnClickListener {
            val p = currentPath()
            if (!p.startsWith("/")) {
                Toast.makeText(this, "路径无效", Toast.LENGTH_SHORT).show()
                return@setOnClickListener
            }
            Prefs.backupHome = p
            finish()
        }

        load()
    }

    override fun onSupportNavigateUp(): Boolean {
        finish()
        return true
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        // 新建文件夹
        val add = menu.add(0, 1, 0, "新建文件夹")
        add.setIcon(android.R.drawable.ic_menu_add)
        add.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        // 刷新
        val refresh = menu.add(0, 2, 0, "刷新")
        refresh.setIcon(android.R.drawable.ic_popup_sync)
        refresh.setShowAsAction(MenuItem.SHOW_AS_ACTION_ALWAYS)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        when (item.itemId) {
            1 -> newFolder()
            2 -> load()
        }
        return super.onOptionsItemSelected(item)
    }

    private fun newFolder() {
        val input = EditText(this)
        AlertDialog.Builder(this)
            .setTitle("新建文件夹")
            .setView(input)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.ok) { _, _ ->
                val name = input.text.toString().trim().trim('/')
                if (name.isEmpty()) return@setPositiveButton
                Root.su("mkdir -p ${Root.esc(currentPath().trimEnd('/') + "/" + name)}")
                load()
            }
            .show()
    }

    private fun load() {
        val p = currentPath()
        Thread {
            val dirs = try {
                // /sdcard 这类路径是指向 /storage/self/primary 的符号链接，先解析成真实路径再列目录
                val real = Root.su("realpath ${Root.esc(p)} 2>/dev/null").firstOrNull()?.trim().orEmpty()
                val target = if (real.startsWith("/")) real else p
                Root.su("find ${Root.esc(target)} -mindepth 1 -maxdepth 1 -type d 2>/dev/null")
                    .map { it.trim().substringAfterLast('/') }
                    .filter { it.isNotEmpty() }
                    .sortedBy { it.lowercase() }
            } catch (t: Throwable) {
                Logger.log("FolderPicker.load", t)
                emptyList()
            }
            runOnUiThread {
                items.clear()
                if (p != "/") items.add("..")
                items.addAll(dirs)
                adapter.notifyDataSetChanged()
            }
        }.start()
    }

    private class FolderAdapter(
        val items: List<String>,
        val onClick: (String) -> Unit
    ) : RecyclerView.Adapter<FolderAdapter.H>() {

        class H(parent: ViewGroup) : RecyclerView.ViewHolder(
            android.view.LayoutInflater.from(parent.context)
                .inflate(R.layout.item_folder, parent, false)
        ) {
            val name: TextView = itemView.findViewById(R.id.name)
        }

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) = H(parent)
        override fun getItemCount() = items.size
        override fun onBindViewHolder(h: H, position: Int) {
            h.name.text = items[position]
            h.itemView.setOnClickListener { onClick(items[h.bindingAdapterPosition]) }
        }
    }
}
