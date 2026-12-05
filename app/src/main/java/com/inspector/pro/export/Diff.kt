package com.inspector.pro.export

import com.inspector.pro.model.Capture
import com.inspector.pro.model.UiNode

data class DiffItem(val a: UiNode?, val b: UiNode?, val fields: List<String>)
data class DiffResult(val added: List<DiffItem>, val removed: List<DiffItem>, val changed: List<DiffItem>)

object Diff {
    private fun keyed(c: Capture): LinkedHashMap<String, UiNode> {
        val seen = HashMap<String, Int>()
        val out = LinkedHashMap<String, UiNode>()
        for (n in c.nodes) {
            val base = n.resourceId ?: "${n.className}|${n.text ?: n.contentDescription ?: ""}"
            val k = (seen[base] ?: 0)
            seen[base] = k + 1
            out["$base#$k"] = n
        }
        return out
    }

    fun compare(a: Capture, b: Capture): DiffResult {
        val ma = keyed(a)
        val mb = keyed(b)
        val added = mb.filterKeys { it !in ma }.values.map { DiffItem(null, it, emptyList()) }
        val removed = ma.filterKeys { it !in mb }.values.map { DiffItem(it, null, emptyList()) }
        val changed = ArrayList<DiffItem>()
        for ((k, na) in ma) {
            val nb = mb[k] ?: continue
            val f = ArrayList<String>()
            if (na.left != nb.left || na.top != nb.top) f.add("position ${na.left},${na.top} → ${nb.left},${nb.top}")
            if (na.width != nb.width || na.height != nb.height) f.add("size ${na.width}×${na.height} → ${nb.width}×${nb.height}")
            if (na.text != nb.text) f.add("text '${na.text ?: ""}' → '${nb.text ?: ""}'")
            if (na.contentDescription != nb.contentDescription) f.add("description changed")
            if (na.enabled != nb.enabled) f.add("enabled ${na.enabled} → ${nb.enabled}")
            if (na.clickable != nb.clickable) f.add("clickable ${na.clickable} → ${nb.clickable}")
            if (na.checked != nb.checked) f.add("checked ${na.checked} → ${nb.checked}")
            if (na.bgColor != null && nb.bgColor != null && na.bgColor != nb.bgColor) f.add("bg ${na.bgColor} → ${nb.bgColor} (est.)")
            if (f.isNotEmpty()) changed.add(DiffItem(na, nb, f))
        }
        return DiffResult(added, removed, changed)
    }
}
