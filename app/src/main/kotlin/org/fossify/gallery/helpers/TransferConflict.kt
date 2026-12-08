package org.fossify.gallery.helpers

import java.io.IOException

// What a copy or move onto pCloud or a share does with a name the destination folder already has.
//
// FAIL is what every transfer starts with: the file is not written, the transfer counts it as
// failed and keeps it as a TransferConflict, and the result notification takes the user to the
// question of what to do with it (TransferConflictDialog). That question is where the other two
// come from: OVERWRITE writes over what is there, NUMBER writes beside it as "name (1)", which is
// what every copy did without asking before
enum class OnNameTaken { FAIL, OVERWRITE, NUMBER }

// Thrown by a transfer for a file whose name the destination already has, under FAIL. Not a
// failure of the storage: nothing was written, and the file is still where it came from
class NameTakenException(val existingPath: String) : IOException("\"${existingPath.substringAfterLast('/')}\" is already there")

// Where a file named [name] goes in [folder], under [onTaken]. [isTaken] is asked about whole
// paths, the way availableName() asks. Kept out of the services so that it can be asked without a
// storage
sealed class NameDecision {
    // a name nobody has: written as a new file
    data class Create(val path: String) : NameDecision()

    // the name is taken and the user said to write over it
    data class Overwrite(val path: String) : NameDecision()
}

fun decideName(folder: String, name: String, onTaken: OnNameTaken, isTaken: (path: String) -> Boolean): NameDecision {
    val path = "$folder/$name"
    if (!isTaken(path)) {
        return NameDecision.Create(path)
    }

    return when (onTaken) {
        OnNameTaken.FAIL -> throw NameTakenException(path)
        OnNameTaken.OVERWRITE -> NameDecision.Overwrite(path)
        OnNameTaken.NUMBER -> NameDecision.Create(availableName(folder, name, isTaken))
    }
}

// A file a transfer did not write because its name was taken, kept until the user has said what
// to do with it. [service] and [kind] name the transfer it came from (PCloudTransferService or
// SmbTransferService and the Kind there), so that the answer goes back the same way it came
data class TransferConflict(
    val id: String,
    val service: Service,
    val kind: String,
    val source: String,
    val destinationFolder: String,
    val isCopy: Boolean,
    val existingPath: String
) {
    enum class Service { PCLOUD, SMB }
}

// One transfer job to queue again: the files of the conflicts answered the same way that came from
// the same transfer into the same folder
data class ConflictRetry(
    val service: TransferConflict.Service,
    val kind: String,
    val destinationFolder: String,
    val isCopy: Boolean,
    val onTaken: OnNameTaken,
    val sources: List<String>
)

// The answers, as few jobs as they make. A skipped conflict is not in [answers] at all: there is
// nothing to queue for it. The order of the files within a job is the order they were answered in
fun retriesFor(answers: List<Pair<TransferConflict, OnNameTaken>>): List<ConflictRetry> =
    answers
        .filter { it.second != OnNameTaken.FAIL }
        .groupBy({ (conflict, onTaken) -> ConflictRetryKey(conflict.service, conflict.kind, conflict.destinationFolder, conflict.isCopy, onTaken) }) { it.first.source }
        .map { (key, sources) -> ConflictRetry(key.service, key.kind, key.destinationFolder, key.isCopy, key.onTaken, sources) }

private data class ConflictRetryKey(
    val service: TransferConflict.Service,
    val kind: String,
    val destinationFolder: String,
    val isCopy: Boolean,
    val onTaken: OnNameTaken
)

// the path a decision writes to, whichever it is
fun NameDecision.target(): String = when (this) {
    is NameDecision.Create -> path
    is NameDecision.Overwrite -> path
}
