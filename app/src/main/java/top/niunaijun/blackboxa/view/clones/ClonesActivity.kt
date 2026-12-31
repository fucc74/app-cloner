package top.niunaijun.blackboxa.view.clones

import android.text.format.DateUtils
import android.text.format.Formatter
import android.view.Menu
import android.view.MenuItem
import androidx.appcompat.widget.SearchView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.Job
import top.niunaijun.blackboxa.app.AppManager
import top.niunaijun.blackboxa.util.AutoClose
import top.niunaijun.blackboxa.util.CloneSize
import androidx.appcompat.widget.PopupMenu
import top.niunaijun.blackboxa.bean.AppInfo
import top.niunaijun.blackboxa.util.CloneDialogs
import top.niunaijun.blackboxa.util.CloneIcon
import top.niunaijun.blackboxa.util.CloneLauncher
import top.niunaijun.blackboxa.util.CloneStore
import top.niunaijun.blackboxa.util.ShortcutUtil
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.util.SpaceNames
import top.niunaijun.blackboxa.databinding.ActivityClonesBinding
import top.niunaijun.blackboxa.databinding.ItemCloneBinding
import top.niunaijun.blackboxa.util.CloneNames
import top.niunaijun.blackboxa.util.inflate
import top.niunaijun.blackboxa.util.toast
import top.niunaijun.blackboxa.view.base.BaseActivity

/** Tutti i cloni di tutti gli utenti in un'unica lista, con le note. */
class ClonesActivity : BaseActivity() {

    private data class Clone(
        val userId: Int,
        val packageName: String,
        val name: String,
        val userName: String,
        val icon: Drawable?,
        val note: String,
        val spaceName: String,
        val lastLaunch: Long,
        /** Null finché non è stato calcolato. */
        val size: Long? = null
    ) {
        fun matches(query: String) = listOf(name, spaceName, note).any { it.contains(query, ignoreCase = true) }
    }

    private enum class Sort(val label: Int, val comparator: Comparator<Clone>) {
        NAME(R.string.sort_name, compareBy<Clone> { it.name.lowercase() }.thenBy { it.userId }),
        SPACE(R.string.sort_space, compareBy<Clone> { it.userId }.thenBy { it.name.lowercase() }),
        RECENT(R.string.sort_recent, compareByDescending<Clone> { it.lastLaunch }.thenBy { it.name.lowercase() }),
        SIZE(R.string.sort_size, compareByDescending<Clone> { it.size ?: 0 }.thenBy { it.name.lowercase() })
    }

    private val viewBinding: ActivityClonesBinding by inflate()

    /** Tutti i cloni; [clones] sono quelli mostrati dopo ricerca e ordinamento. */
    private var all = listOf<Clone>()

    private var clones = listOf<Clone>()

    private var query = ""

    private var loading: Job? = null

    private val adapter = Adapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        query = savedInstanceState?.getString(KEY_QUERY).orEmpty()
        setContentView(viewBinding.root)
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.all_clones, true)
        viewBinding.recyclerView.layoutManager = LinearLayoutManager(this)
        viewBinding.recyclerView.adapter = adapter
    }

    override fun onStart() {
        super.onStart()
        load()
    }

    private fun load() {
        loading?.cancel()
        loading = lifecycleScope.launch {
            val list = withContext(Dispatchers.IO) {
                AutoClose.closeIdle(applicationContext)
                readClones()
            }
            // Le dimensioni già note restano visibili mentre si ricalcolano.
            val known = all.associate { (it.userId to it.packageName) to it.size }
            all = list.map { it.copy(size = known[it.userId to it.packageName]) }
            refresh()
            all = withContext(Dispatchers.IO) {
                list.map { it.copy(size = CloneSize.of(it.userId, it.packageName)) }
            }
            refresh()
        }
    }

    private fun sort() = Sort.values().firstOrNull {
        it.name == AppManager.mRemarkSharedPreferences.getString(KEY_SORT, null)
    } ?: Sort.NAME

    private fun refresh() {
        clones = all.filter { it.matches(query) }.sortedWith(sort().comparator)
        adapter.notifyDataSetChanged()
        viewBinding.empty.setText(if (all.isEmpty()) R.string.no_clones else R.string.no_results)
        viewBinding.empty.visibility = if (clones.isEmpty()) View.VISIBLE else View.GONE
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.menu_clones, menu)
        val item = menu.findItem(R.id.clones_search)
        val search = item.actionView as SearchView
        search.queryHint = getString(R.string.search_hint)
        if (query.isNotEmpty()) {
            val previous = query
            item.expandActionView()
            search.setQuery(previous, false)
        }
        search.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(text: String) = true

            override fun onQueryTextChange(text: String): Boolean {
                query = text.trim()
                refresh()
                return true
            }
        })
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        if (item.itemId != R.id.clones_sort) return super.onOptionsItemSelected(item)
        val options = Sort.values()
        MaterialAlertDialogBuilder(this)
            .setTitle(R.string.sort)
            .setSingleChoiceItems(options.map { getString(it.label) }.toTypedArray(), sort().ordinal) { dialog, index ->
                AppManager.mRemarkSharedPreferences.edit().putString(KEY_SORT, options[index].name).apply()
                refresh()
                dialog.dismiss()
            }
            .show()
        return true
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_QUERY, query)
    }

    private fun details(clone: Clone): String {
        val used = if (clone.lastLaunch == 0L) {
            getString(R.string.never_launched)
        } else {
            val time = DateUtils.getRelativeTimeSpanString(
                clone.lastLaunch, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS
            )
            getString(R.string.last_launched, time)
        }
        return listOfNotNull(used, clone.size?.let { Formatter.formatShortFileSize(this, it) }).joinToString(" · ")
    }

    private fun readClones(): List<Clone> {
        val core = BlackBoxCore.get()
        val pm = BlackBoxCore.getPackageManager()
        return core.users.flatMap { user ->
            val userName = SpaceNames.get(user.id)
            core.getInstalledApplications(0, user.id).orEmpty()
                .filterNot { GmsCore.isGoogleAppOrService(it.packageName) }
                .filter { CloneStore.isVisible(user.id, it.packageName) }
                .map { info ->
                Clone(
                    user.id,
                    info.packageName,
                    CloneNames.get(user.id, info.packageName)
                        ?: runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName),
                    listOfNotNull(
                        userName,
                        getString(R.string.disposable_short).takeIf { CloneStore.isDisposable(user.id, info.packageName) },
                        getString(R.string.running_short).takeIf { AutoClose.isRunning(user.id, info.packageName) }
                    ).joinToString(" · "),
                    CloneIcon.build(user.id, info.packageName, runCatching { pm.getApplicationIcon(info) }.getOrNull()),
                    visibleNote(user.id, info.packageName),
                    userName,
                    CloneStore.lastLaunch(user.id, info.packageName)
                )
            }
        }
    }

    private fun visibleNote(userId: Int, pkg: String): String {
        val note = CloneStore.note(userId, pkg)
        return if (note.isNotEmpty() && CloneStore.isLocked(userId, pkg)) getString(R.string.note_protected) else note
    }

    private fun launchClone(clone: Clone) {
        lifecycleScope.launch {
            val started = withContext(Dispatchers.IO) {
                runCatching { CloneLauncher.launch(clone.userId, clone.packageName) }.getOrDefault(false)
            }
            if (!started) toast(R.string.start_fail)
        }
    }

    private fun showMenu(anchor: View, clone: Clone) {
        val menu = PopupMenu(this, anchor)
        menu.inflate(R.menu.app_menu)
        // Cancellare e disinstallare si fa dalla schermata dello spazio.
        menu.menu.removeItem(R.id.app_clear)
        menu.menu.removeItem(R.id.app_remove)
        if (CloneStore.isHidden(clone.userId, clone.packageName)) {
            menu.menu.findItem(R.id.app_hide).setTitle(R.string.app_unhide)
        }
        if (CloneStore.isLocked(clone.userId, clone.packageName)) {
            menu.menu.findItem(R.id.app_lock_clone).setTitle(R.string.app_unlock_clone)
        }
        menu.setOnMenuItemClickListener { item ->
            val userId = clone.userId
            val pkg = clone.packageName
            when (item.itemId) {
                R.id.app_rename -> CloneNames.showRenameDialog(this, userId, pkg, clone.name) { load() }
                R.id.app_color -> CloneDialogs.pickColor(this, userId, pkg) { load() }
                R.id.app_mask -> CloneDialogs.pickMask(this, CloneStore.mask(userId, pkg)) {
                    CloneStore.setMask(userId, pkg, it)
                    load()
                }
                R.id.app_note -> CloneActionActivity.start(this, CloneActionActivity.ACTION_NOTE, userId, pkg)
                R.id.app_icon -> CloneActionActivity.start(this, CloneActionActivity.ACTION_ICON, userId, pkg)
                R.id.app_lock_clone -> CloneActionActivity.start(this, CloneActionActivity.ACTION_LOCK, userId, pkg)
                R.id.app_hide -> {
                    CloneStore.setHidden(userId, pkg, !CloneStore.isHidden(userId, pkg))
                    load()
                }
                R.id.app_stop -> lifecycleScope.launch {
                    withContext(Dispatchers.IO) { CloneLauncher.stop(userId, pkg) }
                    toast(getString(R.string.is_stop, clone.name))
                    load()
                }
                R.id.app_shortcut -> ShortcutUtil.createShortcut(
                    this, userId, AppInfo(clone.name, clone.icon, pkg, "", false)
                )
            }
            true
        }
        menu.show()
    }

    private inner class Holder(val binding: ItemCloneBinding) : RecyclerView.ViewHolder(binding.root)

    private inner class Adapter : RecyclerView.Adapter<Holder>() {

        override fun onCreateViewHolder(parent: ViewGroup, viewType: Int) =
            Holder(ItemCloneBinding.inflate(LayoutInflater.from(parent.context), parent, false))

        override fun getItemCount() = clones.size

        override fun onBindViewHolder(holder: Holder, position: Int) {
            val clone = clones[position]
            holder.binding.icon.setImageDrawable(clone.icon)
            holder.binding.name.text = clone.name
            holder.binding.user.text = clone.userName
            holder.binding.info.text = details(clone)
            holder.binding.note.text = clone.note
            holder.binding.note.visibility = if (clone.note.isEmpty()) View.GONE else View.VISIBLE
            holder.itemView.setOnClickListener { launchClone(clone) }
            holder.itemView.setOnLongClickListener {
                showMenu(it, clone)
                true
            }
        }
    }

    private companion object {
        const val KEY_SORT = "CloneSort"
        const val KEY_QUERY = "query"
    }
}
