package it.unimi.thetacamera.utils

import android.util.Log
import org.webrtc.SessionDescription
import java.util.Arrays
import java.util.regex.Matcher
import java.util.regex.Pattern

private const val TAG = "Sdp"

fun SessionDescription.changeCodec(codec: String, isAudio: Boolean = false): SessionDescription {
    val modifiedSdp = modifyCodecInSdp(this.description, codec, isAudio)
    return SessionDescription(this.type, modifiedSdp)
}

fun SessionDescription.setMediaBitrate(bitrateKbps: Int, isAudio: Boolean): SessionDescription {
    if (bitrateKbps <= 0) return this
    val modifiedSdp = updateMediaDescription(this.description, bitrateKbps, isAudio)
    return SessionDescription(this.type, modifiedSdp)
}

/**
 * Change the codec of the sdp
 */
private fun modifyCodecInSdp(sdp: String, codec: String, isAudio: Boolean): String {
    val lines = sdp.split("\r\n".toRegex()).dropLastWhile { it.isEmpty() }
        .toTypedArray()
    val mLineIndex: Int = findMediaDescriptionLine(isAudio, lines)
    if (mLineIndex == -1) {
        return sdp
    }
    // A list with all the payload types with name `codec`. The payload types are integers in the
    // range 96-127, but they are stored as strings here.
    val codecPayloadTypes: MutableList<String> = ArrayList()
    // a=rtpmap:<payload type> <encoding name>/<clock rate> [/<encoding parameters>]
    val codecPattern: Pattern = Pattern.compile("^a=rtpmap:(\\d+) $codec(/\\d+)+[\r]?$")
    for (line in lines) {
        val codecMatcher: Matcher = codecPattern.matcher(line)
        if (codecMatcher.matches()) {
            codecPayloadTypes.add(codecMatcher.group(1))
        }
    }
    if (codecPayloadTypes.isEmpty()) {
        return sdp
    }
    val newMLine: String = reorderPayloadTypes(codecPayloadTypes, lines[mLineIndex])
        ?: return sdp
    lines[mLineIndex] = newMLine
    return joinString(Arrays.asList(*lines), "\r\n", true /* delimiterAtEnd */)
}

/**
 *  Returns the line number containing "m=audio|video", or -1 if no such line exists.
 */
private fun findMediaDescriptionLine(isAudio: Boolean, sdpLines: Array<String>): Int {
    val mediaDescription = if (isAudio) "m=audio " else "m=video "
    for (i in sdpLines.indices) {
        if (sdpLines[i].startsWith(mediaDescription)) {
            return i
        }
    }
    return -1
}

/**
 * Reorders the payload types in the media description line to match the preferred order.
 */
private fun reorderPayloadTypes(preferredPayloadTypes: List<String>, mLine: String): String? {
    // The format of the media description line should be: m=<media> <port> <proto> <fmt> ...
    val origLineParts = Arrays.asList(*mLine.split(" ".toRegex()).dropLastWhile { it.isEmpty() }
        .toTypedArray())
    if (origLineParts.size <= 3) {
        return null
    }
    val header: List<String> = origLineParts.subList(0, 3)
    val unpreferredPayloadTypes: MutableList<String> =
        ArrayList(origLineParts.subList(3, origLineParts.size))
    unpreferredPayloadTypes.removeAll(preferredPayloadTypes)
    // Reconstruct the line with `preferredPayloadTypes` moved to the beginning of the payload
    // types.
    val newLineParts: MutableList<String> = ArrayList()
    newLineParts.addAll(header)
    newLineParts.addAll(preferredPayloadTypes)
    newLineParts.addAll(unpreferredPayloadTypes)
    return joinString(newLineParts, " ", false /* delimiterAtEnd */)
}

private fun joinString(
    s: Iterable<CharSequence?>, delimiter: String, delimiterAtEnd: Boolean
): String {
    val iter = s.iterator()
    if (!iter.hasNext()) {
        return ""
    }
    val buffer = StringBuilder(iter.next())
    while (iter.hasNext()) {
        buffer.append(delimiter).append(iter.next())
    }
    if (delimiterAtEnd) {
        buffer.append(delimiter)
    }
    return buffer.toString()
}

private fun updateMediaDescription(sdp: String, bitrateKbps: Int, isAudio: Boolean): String {
    val lines = sdp.split("\n").toTypedArray()
    var mLineIndex = findMediaDescriptionLine(isAudio, lines)

    if (mLineIndex == -1) {
        Log.w(TAG, "No media description line found, can't change bitrate to $bitrateKbps")
        return sdp
    }

    mLineIndex++
    // Skip i and c lines
    while (lines[mLineIndex].startsWith("i=") || lines[mLineIndex].startsWith("c=")) {
        mLineIndex++
    }

    // If we're on a "b" line, replace it
    val newLines = if (lines[mLineIndex].startsWith("b")) {
        Logger.log(TAG, "Replaced b line at line $mLineIndex")
        lines[mLineIndex] = "b=AS:$bitrateKbps"
        lines.toMutableList()
    } else {    // Otherwise, add a new "b" line
        Logger.log(TAG, "Adding new b line before line $mLineIndex")
        lines.toMutableList().apply {
            add(mLineIndex, "b=AS:$bitrateKbps")
        }
    }

    return newLines.joinToString("\n")
}