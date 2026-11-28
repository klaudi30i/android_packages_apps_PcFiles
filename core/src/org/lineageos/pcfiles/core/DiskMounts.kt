package org.lineageos.pcfiles.core

/**
 * Partitions Disks (PcDisks) mounted: its service mounts them under [ROOT], and the mounts reach this app's
 * mount namespace by propagation, so they are read from the app's own /proc/self/mountinfo.
 */
object DiskMounts {
    const val ROOT = "/mnt/pcdisks"
    private const val STAGING = ".stage"

    /** sda1, nvme0n1p2, mmcblk0p1, vdb3...: the name Disks gives a partition without a label. */
    private val PARTITION_NAME = Regex("(?:[shv]d[a-z]+|xvd[a-z]+)[0-9]*|(?:nvme[0-9]+n[0-9]+|mmcblk[0-9]+)(?:p[0-9]+)?")

    /** The mount points right under [ROOT], in mount order, once each. */
    fun parse(mountinfo: String): List<String> = mountinfo.lineSequence()
        .mapNotNull { line -> line.split(' ').getOrNull(MOUNT_POINT_FIELD)?.let(::decode) }
        .filter { isDiskMount(it) }
        .distinct()
        .toList()

    private fun isDiskMount(path: String): Boolean {
        val name = path.removePrefix("$ROOT/").takeIf { path.startsWith("$ROOT/") } ?: return false
        return name.isNotEmpty() && '/' !in name && name != STAGING
    }

    /** True when the folder is named after the partition, not after a label. */
    fun isUnlabeled(name: String): Boolean = PARTITION_NAME.matches(name)

    /** mountinfo writes space, tab, newline and backslash as \ooo. */
    private fun decode(field: String): String = ESCAPE.replace(field) { it.groupValues[1].toInt(8).toChar().toString() }

    private const val MOUNT_POINT_FIELD = 4
    private val ESCAPE = Regex("\\\\([0-3][0-7][0-7])")
}
