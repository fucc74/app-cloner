package top.niunaijun.blackboxa.view.clones

import top.niunaijun.blackbox.fake.frameworks.BActivityManager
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
        val note: String
    )

    private val viewBinding: ActivityClonesBinding by inflate()

    private var clones = listOf<Clone>()

    private val adapter = Adapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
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
        lifecycleScope.launch {
            clones = withContext(Dispatchers.IO) { readClones() }
            adapter.notifyDataSetChanged()
            viewBinding.empty.visibility = if (clones.isEmpty()) View.VISIBLE else View.GONE
        }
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
                        getString(R.string.running_short).takeIf { isRunning(user.id, info.packageName) }
                    ).joinToString(" · "),
                    CloneIcon.build(user.id, info.packageName, runCatching { pm.getApplicationIcon(info) }.getOrNull()),
                    visibleNote(user.id, info.packageName)
                )
            }
        }.sortedWith(compareBy({ it.name.lowercase() }, { it.userId }))
    }

    private fun visibleNote(userId: Int, pkg: String): String {
        val note = CloneStore.note(userId, pkg)
        return if (note.isNotEmpty() && CloneStore.isLocked(userId, pkg)) getString(R.string.note_protected) else note
    }

    private fun isRunning(userId: Int, pkg: String) = runCatching {
        BActivityManager.get().getRunningAppProcesses(pkg, userId).mAppProcessInfoList.isNotEmpty()
    }.getOrDefault(false)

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
            holder.binding.note.text = clone.note
            holder.binding.note.visibility = if (clone.note.isEmpty()) View.GONE else View.VISIBLE
            holder.itemView.setOnClickListener { launchClone(clone) }
            holder.itemView.setOnLongClickListener {
                showMenu(it, clone)
                true
            }
        }
    }
}
