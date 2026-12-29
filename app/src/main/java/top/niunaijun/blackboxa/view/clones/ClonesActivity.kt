package top.niunaijun.blackboxa.view.clones

import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.niunaijun.blackbox.BlackBoxCore
import top.niunaijun.blackbox.core.GmsCore
import top.niunaijun.blackboxa.R
import top.niunaijun.blackboxa.app.AppManager
import top.niunaijun.blackboxa.databinding.ActivityClonesBinding
import top.niunaijun.blackboxa.databinding.ItemCloneBinding
import top.niunaijun.blackboxa.util.CloneNames
import top.niunaijun.blackboxa.util.inflate
import top.niunaijun.blackboxa.util.toast
import top.niunaijun.blackboxa.view.base.BaseActivity

/** Tutti i cloni di tutti gli utenti in un'unica griglia. */
class ClonesActivity : BaseActivity() {

    private data class Clone(
        val userId: Int,
        val packageName: String,
        val name: String,
        val userName: String,
        val icon: Drawable?
    )

    private val viewBinding: ActivityClonesBinding by inflate()

    private var clones = listOf<Clone>()

    private val adapter = Adapter()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(viewBinding.root)
        initToolbar(viewBinding.toolbarLayout.toolbar, R.string.all_clones, true)
        viewBinding.recyclerView.layoutManager = GridLayoutManager(this, 4)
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
            val userName = AppManager.mRemarkSharedPreferences
                .getString("Remark${user.id}", null)
                .takeUnless { it.isNullOrEmpty() } ?: "User ${user.id}"
            core.getInstalledApplications(0, user.id).orEmpty()
                .filterNot { GmsCore.isGoogleAppOrService(it.packageName) }
                .map { info ->
                Clone(
                    user.id,
                    info.packageName,
                    CloneNames.get(user.id, info.packageName)
                        ?: runCatching { pm.getApplicationLabel(info).toString() }.getOrDefault(info.packageName),
                    userName,
                    runCatching { pm.getApplicationIcon(info) }.getOrNull()
                )
            }
        }.sortedWith(compareBy({ it.name.lowercase() }, { it.userId }))
    }

    private fun launchClone(clone: Clone) {
        lifecycleScope.launch {
            val started = withContext(Dispatchers.IO) {
                runCatching { BlackBoxCore.get().launchApk(clone.packageName, clone.userId) }.getOrDefault(false)
            }
            if (!started) toast(R.string.start_fail)
        }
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
            holder.itemView.setOnClickListener { launchClone(clone) }
            holder.itemView.setOnLongClickListener {
                CloneNames.showRenameDialog(this@ClonesActivity, clone.userId, clone.packageName, clone.name) { load() }
                true
            }
        }
    }
}
