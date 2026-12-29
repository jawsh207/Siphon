package app.tube.siphon.data

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

/** A group of subscribed channels, such as News or Music: its name and the ids of its channels. */
data class ChannelGroup(val id: Long, val name: String, val channelIds: Set<String>)

/** The groups with their channels, by name, from the database's rows. */
fun groupsOf(rows: List<GroupRow>, members: List<GroupMember>): List<ChannelGroup> {
    val byGroup = members.groupBy({ it.groupId }, { it.channelId })
    return rows.map { ChannelGroup(it.id, it.name, byGroup[it.id].orEmpty().toSet()) }.sortedBy { it.name.lowercase() }
}

/**
 * Groups the user sorts their subscriptions into, to look at the feed and the Subs tab a group at
 * a time. A channel can be in several. Unsubscribing doesn't take a channel out of its groups, so
 * it's back in them if it's subscribed to again (Undo, say).
 */
class ChannelGroups(private val dao: GroupDao) {
    /** Every group, by name, updating as they change. */
    fun observeAll(): Flow<List<ChannelGroup>> = combine(dao.observeGroups(), dao.observeMembers(), ::groupsOf)

    /** Makes an empty group called [name] and returns its id. */
    suspend fun create(name: String): Long = dao.insert(GroupRow(name = name.trim(), createdAt = System.currentTimeMillis()))

    /** Renames a group. */
    suspend fun rename(id: Long, name: String) = dao.rename(id, name.trim())

    /** Deletes a group; its channels stay subscribed to. */
    suspend fun delete(id: Long) = dao.delete(id)

    /** Puts a channel in a group, or takes it out. */
    suspend fun setMember(id: Long, channelId: String, member: Boolean) {
        if (member) dao.add(GroupMember(id, channelId)) else dao.remove(id, channelId)
    }
}
