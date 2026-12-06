package tv.amiro.core.filter

import org.junit.Assert.assertEquals
import org.junit.Test

class ClassifyRequestTest {
    @Test fun mainFrame_isDocument() = assertEquals(ResourceType.DOCUMENT, classifyRequest("https://a.com/", true, "text/html"))
    @Test fun htmlSubframe_isSubdocument() = assertEquals(ResourceType.SUBDOCUMENT, classifyRequest("https://a.com/embed", false, "text/html,application/xhtml+xml"))
    @Test fun css_byAccept() = assertEquals(ResourceType.STYLESHEET, classifyRequest("https://a.com/x", false, "text/css,*/*;q=0.1"))
    @Test fun image_byAccept() = assertEquals(ResourceType.IMAGE, classifyRequest("https://a.com/x", false, "image/avif,image/webp,*/*"))
    @Test fun script_byExtension() = assertEquals(ResourceType.SCRIPT, classifyRequest("https://a.com/x.js?v=1", false, "*/*"))
    @Test fun font_byExtension() = assertEquals(ResourceType.FONT, classifyRequest("https://a.com/f.woff2", false, "*/*"))
    @Test fun media_byExtension() = assertEquals(ResourceType.MEDIA, classifyRequest("https://a.com/v/seg1.ts", false, null))
    @Test fun json_isXhr() = assertEquals(ResourceType.XHR, classifyRequest("https://a.com/api", false, "application/json, text/plain, */*"))
    @Test fun unknown_isOther() = assertEquals(ResourceType.OTHER, classifyRequest("https://a.com/api", false, "*/*"))
}
