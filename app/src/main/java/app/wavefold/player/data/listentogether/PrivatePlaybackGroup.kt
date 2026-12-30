package app.wavefold.player.data.listentogether

import java.io.Closeable
import java.io.IOException
import java.security.GeneralSecurityException
import java.util.UUID
import java.util.concurrent.Callable
import java.util.concurrent.Executors

/**
 * One logical private room, many separately admitted recipients. No fixed participant
 * count: each recipient has a separate encrypted mailbox, on any configured trusted
 * relay. Resource saturation is reported by the relay; an admission cannot bypass it.
 *
 * Not yet connected to the invitation/admission UI. Only supply recipient keys verified
 * out of band by the host. Each admission requires a fresh recipient key, and the guest
 * must receive its access and the host key via the authorized admission flow.
 *
 * All calls run off the main thread. Membership and publication are serialized, while
 * encryption/IO fan-out uses bounded batches. A removed member receives no later state.
 */
internal class PrivatePlaybackGroup : Closeable {
    internal class Admission internal constructor(
        val participant: UUID,
        val mailboxId: String,
        val reader: String,
        hostKey: ByteArray,
        val epoch: Long,
    ) {
        private val pinnedHost = hostKey.copyOf()
        fun authenticatedHostKey(): ByteArray = pinnedHost.copyOf()
        override fun toString() = "PrivatePlaybackGroup.Admission"
    }

    internal data class Delivery(val delivered: Int, val failed: Set<UUID>)

    private class Member(
        val channel: PrivatePlaybackChannel,
        val room: PrivatePlaybackChannel.HostRoom,
        val verifiedKey: ByteArray,
    )

    private val host = AuthenticatedRoomSnapshots.newHost()
    private val hostKey = try { AuthenticatedRoomSnapshots.hostPublicKey(host) }
        catch (failure: Throwable) { host.close(); throw failure }
    private val participants = linkedMapOf<UUID, Member>()
    private val workers = Executors.newFixedThreadPool(PARALLELISM)
    private var sequence = 0L
    private var ended = false

    @Synchronized
    fun count(): Int = participants.size

    @Synchronized
    fun admit(channel: PrivatePlaybackChannel, authenticatedRecipientKey: ByteArray): Admission {
        check(!ended) { "Private room closed" }
        val verified = authenticatedRecipientKey.copyOf()
        PrivateRoomCrypto.validateRecipientKey(verified)
        require(participants.values.none { it.verifiedKey.contentEquals(verified) }) {
            "Recipient already admitted"
        }
        val room = channel.create()
        val id = UUID.randomUUID()
        participants[id] = Member(channel, room, verified)
        return Admission(id, room.id, room.reader, hostKey, EPOCH)
    }

    fun publicHostKey(): ByteArray = hostKey.copyOf()

    /**
     * Seal the capability only for the verified key associated with this member.
     * The independent admission signature domain cannot be replayed as playback.
     */
    @Synchronized
    fun sealAdmission(participant: UUID, inviteNonce: String, requestNonce: String): ByteArray {
        check(!ended)
        val member = participants[participant] ?: error("Participant unavailable")
        val context = PrivateInviteAdmission.admissionPayload(inviteNonce, requestNonce, member.room.reader,member.room.audioKey)
        return AuthenticatedRoomSnapshots.seal(host, member.verifiedKey, member.room.id, EPOCH, 1L,
            context, AuthenticatedRoomSnapshots.Purpose.ADMISSION)
    }

    @Synchronized
    fun publish(state: PrivatePlaybackSnapshot): Delivery {
        check(!ended) { "Private room closed" }
        check(sequence < Long.MAX_VALUE) { "Private room sequence exhausted" }
        val current = ++sequence
        val failed = mutableSetOf<UUID>()
        // Never enqueue one job per participant at once. A larger room uses more batches,
        // not more threads. A later snapshot supersedes older states, with no retry of
        // stale data; a recipient who missed it can still accept the next signed state.
        participants.entries.asSequence().chunked(PARALLELISM).forEach { batch ->
            val futures = workers.invokeAll(batch.map { (id, member) ->
                Callable {
                    try {
                        member.channel.publish(member.room, host, member.verifiedKey, EPOCH, current, state)
                        null
                    } catch (_: IOException) {
                        id
                    } catch (_: GeneralSecurityException) {
                        id
                    }
                }
            })
            futures.forEach { future -> future.get()?.let(failed::add) }
        }
        return Delivery(participants.size - failed.size, failed.toSet())
    }

    /**
     * Local authorization is removed first, even if the server fails to delete its
     * earlier ciphertext. Already shared material cannot be remotely erased.
     */
    @Synchronized
    fun remove(participant: UUID): Boolean {
        val member = participants.remove(participant) ?: return false
        return try {
            member.channel.close(member.room)
            true
        } catch (_: IOException) {
            false
        }
    }

    @Synchronized fun removeMailbox(room:String):Boolean {
        val id=participants.entries.firstOrNull { it.value.room.id==room }?.key ?: return false
        return remove(id)
    }

    @Synchronized
    override fun close() {
        if (ended) return
        ended = true
        val ids = participants.keys.toList()
        try {
            ids.forEach(::remove)
        } finally {
            workers.shutdownNow()
            host.close()
        }
    }

    companion object {
        private const val PARALLELISM = 4
        private const val EPOCH = 1L
    }
}
