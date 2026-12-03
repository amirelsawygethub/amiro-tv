package tv.amiro.core.filter

enum class ResourceType { DOCUMENT, SUBDOCUMENT, SCRIPT, IMAGE, STYLESHEET, XHR, MEDIA, FONT, OTHER;
    internal val bit: Int get() = 1 shl ordinal
}
