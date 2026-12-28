package com.pitter.benchlauncher;

import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.EntityResolver;
import org.xml.sax.InputSource;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;

/**
 * Pure Java EPUB 2 & EPUB 3 reader compatible with Android 4.0.4 (API 15) and host JVM.
 * Uses zero android.* imports and avoids Java 7+/API 19+ features (no try-with-resources or StandardCharsets).
 */
public class EpubBook {
    public static final int DEFAULT_MAX_CHAPTER_BYTES = 2 * 1024 * 1024;
    public static final int DEFAULT_MAX_IMAGE_BYTES = 4 * 1024 * 1024;

    private static final int MAX_XML_BYTES = 2 * 1024 * 1024;
    private static final Pattern ROOTFILE_PATTERN =
            Pattern.compile("full-path\\s*=\\s*[\"']([^\"']+)[\"']", Pattern.CASE_INSENSITIVE);
    private static final Pattern CHARSET_DECL_PATTERN =
            Pattern.compile("(?:encoding|charset)\\s*=\\s*[\"']?([A-Za-z0-9._-]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern XML_PROLOG_PATTERN =
            Pattern.compile("<\\?xml[^>]*\\?>", Pattern.CASE_INSENSITIVE);
    private static final Pattern DOCTYPE_PATTERN =
            Pattern.compile("<!DOCTYPE[^>]*(\\[[^\\]]*\\])?[^>]*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern COMMENT_PATTERN =
            Pattern.compile("<!--.*?-->", Pattern.DOTALL);
    private static final Pattern HEAD_PATTERN =
            Pattern.compile("<head\\b[^>]*>.*?</head>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern STYLE_PATTERN =
            Pattern.compile("<style\\b[^>]*>.*?</style>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SCRIPT_PATTERN =
            Pattern.compile("<script\\b[^>]*>.*?</script>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TITLE_BLOCK_PATTERN =
            Pattern.compile("<title\\b[^>]*>.*?</title>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern SVG_IMAGE_PATTERN =
            Pattern.compile(
                    "<svg\\b[^>]*>(?:(?!</svg>).)*?<image\\b[^>]*?(?:xlink:)?href\\s*=\\s*[\"']([^\"']+)[\"'][^>]*>(?:(?!</svg>).)*?</svg>",
                    Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern LI_OPEN_PATTERN =
            Pattern.compile("<li\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern LI_CLOSE_PATTERN =
            Pattern.compile("</li>", Pattern.CASE_INSENSITIVE);
    private static final Pattern HR_PATTERN =
            Pattern.compile("<hr\\b[^>]*/?>", Pattern.CASE_INSENSITIVE);
    private static final Pattern HTML_BODY_WRAP_PATTERN =
            Pattern.compile("</?(?:html|body)\\b[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern HEADING_EXTRACT_PATTERN =
            Pattern.compile("<(h1|h2|h3|title)\\b[^>]*>(.*?)</\\1>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern TAG_STRIP_PATTERN =
            Pattern.compile("<[^>]+>", Pattern.DOTALL);
    private static final Pattern WS_PATTERN =
            Pattern.compile("\\s+");

    public static final class Chapter {
        public final int index;
        public final String title;
        public final String entryPath;

        public Chapter(int index, String title, String entryPath) {
            this.index = index;
            this.title = title;
            this.entryPath = entryPath;
        }
    }

    private static final class ManifestItem {
        final String id;
        final String resolvedPath;
        final String mediaType;
        final String properties;

        ManifestItem(String id, String resolvedPath, String mediaType, String properties) {
            this.id = id;
            this.resolvedPath = resolvedPath;
            this.mediaType = mediaType;
            this.properties = properties;
        }
    }

    private final ZipFile zipFile;
    private final Map<String, ZipEntry> entryMap;
    private final Map<String, ZipEntry> lowerEntryMap;

    public final String filePath;
    public final String title;
    public final String author;
    public final boolean hasDrm;
    public final List<Chapter> chapters;

    private EpubBook(
            ZipFile zipFile,
            Map<String, ZipEntry> entryMap,
            Map<String, ZipEntry> lowerEntryMap,
            String filePath,
            String title,
            String author,
            boolean hasDrm,
            List<Chapter> chapters) {
        this.zipFile = zipFile;
        this.entryMap = entryMap;
        this.lowerEntryMap = lowerEntryMap;
        this.filePath = filePath;
        this.title = title;
        this.author = author;
        this.hasDrm = hasDrm;
        this.chapters = Collections.unmodifiableList(chapters);
    }

    public static EpubBook open(File epubFile) throws IOException {
        if (epubFile == null || !epubFile.isFile()) {
            throw new IOException("Arquivo EPUB n\u00e3o encontrado.");
        }

        ZipFile zip = new ZipFile(epubFile);
        boolean success = false;
        try {
            Map<String, ZipEntry> entryMap = new HashMap<String, ZipEntry>();
            Map<String, ZipEntry> lowerEntryMap = new HashMap<String, ZipEntry>();
            List<String> allNames = new ArrayList<String>();

            Enumeration<? extends ZipEntry> entries = zip.entries();
            while (entries.hasMoreElements()) {
                ZipEntry entry = entries.nextElement();
                if (entry.isDirectory()) continue;
                String norm = normalizeEntryPath(entry.getName());
                if (norm.length() == 0) continue;
                entryMap.put(norm, entry);
                String lower = norm.toLowerCase(Locale.US);
                if (!lowerEntryMap.containsKey(lower)) {
                    lowerEntryMap.put(lower, entry);
                }
                allNames.add(norm);
            }

            boolean hasDrm = detectDrm(zip, entryMap, lowerEntryMap);

            String opfPath = findOpfPath(zip, entryMap, lowerEntryMap, allNames);
            String bookTitle = stripExtension(epubFile.getName());
            String bookAuthor = "";
            List<String> spinePaths = new ArrayList<String>();
            String navPath = null;
            String ncxPath = null;

            if (opfPath != null) {
                byte[] opfBytes = readZipEntryBytes(zip, entryMap, lowerEntryMap, opfPath, MAX_XML_BYTES);
                if (opfBytes != null && opfBytes.length > 0) {
                    String opfDir = parentDir(opfPath);
                    Document opfDoc = parseXml(opfBytes);
                    if (opfDoc != null) {
                        String parsedTitle = findFirstElementText(opfDoc, "title");
                        if (parsedTitle.length() > 0) {
                            bookTitle = parsedTitle;
                        }
                        String parsedAuthor = findFirstElementText(opfDoc, "creator");
                        if (parsedAuthor.length() > 0) {
                            bookAuthor = parsedAuthor;
                        }

                        Map<String, ManifestItem> manifest = new HashMap<String, ManifestItem>();
                        List<Element> items = getElementsByLocalName(opfDoc, "item");
                        for (int i = 0; i < items.size(); i++) {
                            Element el = items.get(i);
                            String id = el.getAttribute("id");
                            String href = el.getAttribute("href");
                            String mediaType = el.getAttribute("media-type");
                            String properties = el.getAttribute("properties");
                            if (href == null || href.trim().length() == 0) continue;

                            String resolved = resolvePath(opfDir, href);
                            ManifestItem mi = new ManifestItem(
                                    id == null ? "" : id.trim(),
                                    resolved,
                                    mediaType == null ? "" : mediaType.trim().toLowerCase(Locale.US),
                                    properties == null ? "" : properties.trim().toLowerCase(Locale.US));
                            if (mi.id.length() > 0) {
                                manifest.put(mi.id, mi);
                            }
                            if (navPath == null && containsWord(mi.properties, "nav")) {
                                navPath = resolved;
                            }
                            if (ncxPath == null && "application/x-dtbncx+xml".equals(mi.mediaType)) {
                                ncxPath = resolved;
                            }
                        }

                        List<Element> spineEls = getElementsByLocalName(opfDoc, "spine");
                        String tocAttr = "";
                        if (!spineEls.isEmpty()) {
                            String attr = spineEls.get(0).getAttribute("toc");
                            if (attr != null) tocAttr = attr.trim();
                        }
                        if (tocAttr.length() > 0 && manifest.containsKey(tocAttr)) {
                            ncxPath = manifest.get(tocAttr).resolvedPath;
                        }

                        Set<String> seenSpine = new HashSet<String>();
                        List<Element> itemrefs = getElementsByLocalName(opfDoc, "itemref");
                        for (int i = 0; i < itemrefs.size(); i++) {
                            String idref = itemrefs.get(i).getAttribute("idref");
                            if (idref == null) continue;
                            ManifestItem mi = manifest.get(idref.trim());
                            if (mi == null) continue;
                            String resolved = mi.resolvedPath;
                            if (!isHtmlResource(resolved, mi.mediaType)) continue;
                            ZipEntry ze = findEntry(entryMap, lowerEntryMap, resolved);
                            if (ze == null) continue;
                            String actualPath = normalizeEntryPath(ze.getName());
                            if (seenSpine.add(actualPath.toLowerCase(Locale.US))) {
                                spinePaths.add(actualPath);
                            }
                        }
                    }
                }
            }

            if (spinePaths.isEmpty()) {
                spinePaths = fallbackHtmlEntries(allNames);
            }

            Map<String, String> tocTitles = new HashMap<String, String>();
            if (navPath != null) {
                parseEpub3Nav(zip, entryMap, lowerEntryMap, navPath, tocTitles);
            }
            if (ncxPath != null) {
                parseEpub2Ncx(zip, entryMap, lowerEntryMap, ncxPath, tocTitles);
            }

            List<Chapter> chapters = new ArrayList<Chapter>(spinePaths.size());
            for (int i = 0; i < spinePaths.size(); i++) {
                String path = spinePaths.get(i);
                String chTitle = tocTitles.get(path.toLowerCase(Locale.US));
                if (chTitle == null || chTitle.trim().length() == 0) {
                    chTitle = extractChapterHeading(zip, entryMap, lowerEntryMap, path);
                }
                if (chTitle == null || chTitle.trim().length() == 0) {
                    chTitle = "Cap\u00edtulo " + (i + 1);
                }
                chapters.add(new Chapter(i, chTitle.trim(), path));
            }

            EpubBook book = new EpubBook(
                    zip,
                    entryMap,
                    lowerEntryMap,
                    epubFile.getAbsolutePath(),
                    bookTitle.trim().length() > 0 ? bookTitle.trim() : stripExtension(epubFile.getName()),
                    bookAuthor.trim(),
                    hasDrm,
                    chapters);
            success = true;
            return book;
        } finally {
            if (!success) {
                try { zip.close(); } catch (IOException ignored) {}
            }
        }
    }

    public synchronized byte[] readEntryBytes(String entryPath, int maxBytes) throws IOException {
        byte[] data = readZipEntryBytes(zipFile, entryMap, lowerEntryMap, entryPath, maxBytes);
        if (data == null) {
            throw new IOException("Recurso n\u00e3o encontrado no EPUB: " + entryPath);
        }
        return data;
    }

    public synchronized String readChapterHtml(int chapterIndex) throws IOException {
        if (chapterIndex < 0 || chapterIndex >= chapters.size()) {
            throw new IndexOutOfBoundsException("Cap\u00edtulo inv\u00e1lido: " + chapterIndex);
        }
        String path = chapters.get(chapterIndex).entryPath;
        byte[] rawBytes = readEntryBytes(path, DEFAULT_MAX_CHAPTER_BYTES);
        String decoded = decodeHtmlBytes(rawBytes);
        return prepareChapterHtml(decoded);
    }

    public synchronized void close() {
        try {
            zipFile.close();
        } catch (IOException ignored) {}
    }

    public static String parentDir(String entryPath) {
        if (entryPath == null) return "";
        String norm = normalizeEntryPath(entryPath);
        int slash = norm.lastIndexOf('/');
        return slash >= 0 ? norm.substring(0, slash + 1) : "";
    }

    public static String resolvePath(String baseDir, String rawHref) {
        if (rawHref == null) return "";
        String href = rawHref.trim();
        int hashIdx = href.indexOf('#');
        if (hashIdx >= 0) {
            href = href.substring(0, hashIdx);
        }
        int queryIdx = href.indexOf('?');
        if (queryIdx >= 0) {
            href = href.substring(0, queryIdx);
        }
        href = decodePercentUtf8(href);
        href = href.replace('\\', '/');

        String combined;
        if (href.startsWith("/")) {
            combined = href.substring(1);
        } else {
            String base = baseDir == null ? "" : baseDir.replace('\\', '/');
            while (base.startsWith("/")) {
                base = base.substring(1);
            }
            if (base.length() > 0 && !base.endsWith("/")) {
                base = base + "/";
            }
            combined = base + href;
        }
        return normalizeEntryPath(combined);
    }

    public static String prepareChapterHtml(String rawHtml) {
        if (rawHtml == null || rawHtml.length() == 0) return "";
        String s = rawHtml;
        if (s.charAt(0) == '\uFEFF') {
            s = s.substring(1);
        }
        s = XML_PROLOG_PATTERN.matcher(s).replaceAll("");
        s = DOCTYPE_PATTERN.matcher(s).replaceAll("");
        s = COMMENT_PATTERN.matcher(s).replaceAll("");
        s = HEAD_PATTERN.matcher(s).replaceAll("");
        s = STYLE_PATTERN.matcher(s).replaceAll("");
        s = SCRIPT_PATTERN.matcher(s).replaceAll("");
        s = TITLE_BLOCK_PATTERN.matcher(s).replaceAll("");

        Matcher svgMatcher = SVG_IMAGE_PATTERN.matcher(s);
        StringBuffer sb = new StringBuffer();
        while (svgMatcher.find()) {
            String href = svgMatcher.group(1);
            svgMatcher.appendReplacement(sb, Matcher.quoteReplacement("<p><img src=\"" + href + "\"/></p>"));
        }
        svgMatcher.appendTail(sb);
        s = sb.toString();

        s = s.replace("&apos;", "&#39;");
        s = LI_OPEN_PATTERN.matcher(s).replaceAll("<br/>&#8226; ");
        s = LI_CLOSE_PATTERN.matcher(s).replaceAll("");
        s = HR_PATTERN.matcher(s).replaceAll("<p>&#8212;&#8212;&#8212;</p>");
        s = HTML_BODY_WRAP_PATTERN.matcher(s).replaceAll("");
        return s.trim();
    }

    private static boolean detectDrm(
            ZipFile zip,
            Map<String, ZipEntry> entryMap,
            Map<String, ZipEntry> lowerEntryMap) {
        byte[] encBytes = readZipEntryBytes(zip, entryMap, lowerEntryMap, "META-INF/encryption.xml", MAX_XML_BYTES);
        if (encBytes == null || encBytes.length == 0) {
            return false;
        }
        Document doc = parseXml(encBytes);
        if (doc == null) {
            return false;
        }
        List<Element> encDataList = getElementsByLocalName(doc, "EncryptedData");
        for (int i = 0; i < encDataList.size(); i++) {
            Element encData = encDataList.get(i);
            String algo = "";
            List<Element> methods = getElementsByLocalName(encData, "EncryptionMethod");
            if (!methods.isEmpty()) {
                String a = methods.get(0).getAttribute("Algorithm");
                if (a != null) algo = a.toLowerCase(Locale.US);
            }
            if (algo.indexOf("idpf.org/2008/embedding") >= 0) {
                continue;
            }
            List<Element> refs = getElementsByLocalName(encData, "CipherReference");
            for (int j = 0; j < refs.size(); j++) {
                String uri = refs.get(j).getAttribute("URI");
                if (uri == null) continue;
                String lower = uri.toLowerCase(Locale.US);
                boolean isFont = lower.endsWith(".otf") || lower.endsWith(".ttf")
                        || lower.endsWith(".woff") || lower.endsWith(".woff2");
                if (isFont && algo.indexOf("adobe.com/adept") >= 0) {
                    continue;
                }
                if (!isFont) {
                    return true;
                }
            }
        }
        return false;
    }

    private static String findOpfPath(
            ZipFile zip,
            Map<String, ZipEntry> entryMap,
            Map<String, ZipEntry> lowerEntryMap,
            List<String> allNames) {
        byte[] containerBytes = readZipEntryBytes(zip, entryMap, lowerEntryMap, "META-INF/container.xml", MAX_XML_BYTES);
        if (containerBytes != null && containerBytes.length > 0) {
            Document doc = parseXml(containerBytes);
            if (doc != null) {
                List<Element> rootfiles = getElementsByLocalName(doc, "rootfile");
                for (int i = 0; i < rootfiles.size(); i++) {
                    String fp = rootfiles.get(i).getAttribute("full-path");
                    if (fp != null && fp.trim().length() > 0) {
                        return resolvePath("", fp);
                    }
                }
            }
            String text = decodeHtmlBytes(containerBytes);
            Matcher m = ROOTFILE_PATTERN.matcher(text);
            if (m.find()) {
                return resolvePath("", m.group(1));
            }
        }
        for (int i = 0; i < allNames.size(); i++) {
            String name = allNames.get(i);
            if (name.toLowerCase(Locale.US).endsWith(".opf")) {
                return name;
            }
        }
        return null;
    }

    private static void parseEpub3Nav(
            ZipFile zip,
            Map<String, ZipEntry> entryMap,
            Map<String, ZipEntry> lowerEntryMap,
            String navPath,
            Map<String, String> tocTitles) {
        byte[] bytes = readZipEntryBytes(zip, entryMap, lowerEntryMap, navPath, MAX_XML_BYTES);
        if (bytes == null || bytes.length == 0) return;
        Document doc = parseXml(bytes);
        if (doc == null) return;

        List<Element> navs = getElementsByLocalName(doc, "nav");
        Element chosen = null;
        for (int i = 0; i < navs.size(); i++) {
            Element nav = navs.get(i);
            String epubType = nav.getAttribute("epub:type");
            String type = nav.getAttribute("type");
            if (containsWord(epubType, "toc") || containsWord(type, "toc")) {
                chosen = nav;
                break;
            }
        }
        if (chosen == null && !navs.isEmpty()) {
            chosen = navs.get(0);
        }
        if (chosen == null) return;

        String navDir = parentDir(navPath);
        List<Element> anchors = getElementsByLocalName(chosen, "a");
        for (int i = 0; i < anchors.size(); i++) {
            Element a = anchors.get(i);
            String href = a.getAttribute("href");
            String label = cleanWhitespace(a.getTextContent());
            if (href == null || href.trim().length() == 0 || label.length() == 0) continue;
            String resolved = resolvePath(navDir, href);
            String key = resolved.toLowerCase(Locale.US);
            if (!tocTitles.containsKey(key)) {
                tocTitles.put(key, label);
            }
        }
    }

    private static void parseEpub2Ncx(
            ZipFile zip,
            Map<String, ZipEntry> entryMap,
            Map<String, ZipEntry> lowerEntryMap,
            String ncxPath,
            Map<String, String> tocTitles) {
        byte[] bytes = readZipEntryBytes(zip, entryMap, lowerEntryMap, ncxPath, MAX_XML_BYTES);
        if (bytes == null || bytes.length == 0) return;
        Document doc = parseXml(bytes);
        if (doc == null) return;

        String ncxDir = parentDir(ncxPath);
        List<Element> navPoints = getElementsByLocalName(doc, "navPoint");
        for (int i = 0; i < navPoints.size(); i++) {
            Element np = navPoints.get(i);
            Element labelEl = findFirstDirectChild(np, "navLabel");
            String label = "";
            if (labelEl != null) {
                Element textEl = findFirstDirectChild(labelEl, "text");
                if (textEl != null) {
                    label = cleanWhitespace(textEl.getTextContent());
                }
            }
            Element contentEl = findFirstDirectChild(np, "content");
            if (contentEl == null || label.length() == 0) continue;
            String src = contentEl.getAttribute("src");
            if (src == null || src.trim().length() == 0) continue;
            String resolved = resolvePath(ncxDir, src);
            String key = resolved.toLowerCase(Locale.US);
            if (!tocTitles.containsKey(key)) {
                tocTitles.put(key, label);
            }
        }
    }

    private static String extractChapterHeading(
            ZipFile zip,
            Map<String, ZipEntry> entryMap,
            Map<String, ZipEntry> lowerEntryMap,
            String chapterPath) {
        byte[] bytes = readZipEntryBytes(zip, entryMap, lowerEntryMap, chapterPath, 16 * 1024);
        if (bytes == null || bytes.length == 0) return "";
        String snippet = decodeHtmlBytes(bytes);
        String bestTitle = "";
        Matcher m = HEADING_EXTRACT_PATTERN.matcher(snippet);
        while (m.find()) {
            String tag = m.group(1).toLowerCase(Locale.US);
            String text = unescapeBasicEntities(cleanWhitespace(TAG_STRIP_PATTERN.matcher(m.group(2)).replaceAll(" ")));
            if (text.length() == 0 || text.length() > 100) continue;
            if (!"title".equals(tag)) {
                return text;
            }
            if (bestTitle.length() == 0) {
                bestTitle = text;
            }
        }
        return bestTitle;
    }

    private static List<String> fallbackHtmlEntries(List<String> allNames) {
        List<String> allHtml = new ArrayList<String>();
        List<String> nonTocHtml = new ArrayList<String>();
        for (int i = 0; i < allNames.size(); i++) {
            String name = allNames.get(i);
            String lower = name.toLowerCase(Locale.US);
            if (lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm")) {
                allHtml.add(name);
                if (lower.indexOf("toc") < 0 && lower.indexOf("nav") < 0) {
                    nonTocHtml.add(name);
                }
            }
        }
        List<String> chosen = nonTocHtml.isEmpty() ? allHtml : nonTocHtml;
        Collections.sort(chosen, new Comparator<String>() {
            @Override
            public int compare(String a, String b) {
                return a.compareToIgnoreCase(b);
            }
        });
        return chosen;
    }

    private static boolean isHtmlResource(String path, String mediaType) {
        if ("application/xhtml+xml".equals(mediaType) || "text/html".equals(mediaType)) {
            return true;
        }
        String lower = path.toLowerCase(Locale.US);
        return lower.endsWith(".xhtml") || lower.endsWith(".html") || lower.endsWith(".htm");
    }

    private static boolean containsWord(String text, String word) {
        if (text == null || text.length() == 0) return false;
        String[] parts = WS_PATTERN.split(text.trim().toLowerCase(Locale.US));
        for (int i = 0; i < parts.length; i++) {
            if (word.equals(parts[i])) return true;
        }
        return false;
    }

    private static Document parseXml(byte[] bytes) {
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setValidating(false);
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver(new EntityResolver() {
                @Override
                public InputSource resolveEntity(String publicId, String systemId) {
                    return new InputSource(new StringReader(""));
                }
            });
            byte[] cleaned = stripBomBytes(bytes);
            return builder.parse(new ByteArrayInputStream(cleaned));
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] stripBomBytes(byte[] bytes) {
        if (bytes.length >= 3
                && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB
                && (bytes[2] & 0xFF) == 0xBF) {
            byte[] out = new byte[bytes.length - 3];
            System.arraycopy(bytes, 3, out, 0, out.length);
            return out;
        }
        return bytes;
    }

    private static String localNameOf(Node node) {
        String local = node.getLocalName();
        if (local != null && local.length() > 0) {
            return local;
        }
        String name = node.getNodeName();
        if (name == null) return "";
        int colon = name.indexOf(':');
        return colon >= 0 ? name.substring(colon + 1) : name;
    }

    private static List<Element> getElementsByLocalName(Node root, String targetName) {
        List<Element> result = new ArrayList<Element>();
        collectElementsByLocalName(root, targetName, result);
        return result;
    }

    private static void collectElementsByLocalName(Node node, String targetName, List<Element> out) {
        NodeList children = node.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() != Node.ELEMENT_NODE) continue;
            if (targetName.equalsIgnoreCase(localNameOf(child))) {
                out.add((Element) child);
            }
            collectElementsByLocalName(child, targetName, out);
        }
    }

    private static Element findFirstDirectChild(Element parent, String targetName) {
        NodeList children = parent.getChildNodes();
        for (int i = 0; i < children.getLength(); i++) {
            Node child = children.item(i);
            if (child.getNodeType() == Node.ELEMENT_NODE && targetName.equalsIgnoreCase(localNameOf(child))) {
                return (Element) child;
            }
        }
        return null;
    }

    private static String findFirstElementText(Document doc, String targetName) {
        List<Element> els = getElementsByLocalName(doc, targetName);
        for (int i = 0; i < els.size(); i++) {
            String txt = cleanWhitespace(els.get(i).getTextContent());
            if (txt.length() > 0) return txt;
        }
        return "";
    }

    private static ZipEntry findEntry(
            Map<String, ZipEntry> entryMap,
            Map<String, ZipEntry> lowerEntryMap,
            String path) {
        String norm = normalizeEntryPath(path);
        ZipEntry ze = entryMap.get(norm);
        if (ze != null) return ze;
        return lowerEntryMap.get(norm.toLowerCase(Locale.US));
    }

    private static byte[] readZipEntryBytes(
            ZipFile zip,
            Map<String, ZipEntry> entryMap,
            Map<String, ZipEntry> lowerEntryMap,
            String path,
            int maxBytes) {
        ZipEntry ze = findEntry(entryMap, lowerEntryMap, path);
        if (ze == null) return null;
        InputStream in = null;
        try {
            in = zip.getInputStream(ze);
            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int total = 0;
            int n;
            while (total < maxBytes && (n = in.read(buf, 0, Math.min(buf.length, maxBytes - total))) > 0) {
                baos.write(buf, 0, n);
                total += n;
            }
            return baos.toByteArray();
        } catch (IOException e) {
            return null;
        } finally {
            if (in != null) {
                try { in.close(); } catch (IOException ignored) {}
            }
        }
    }

    private static String decodeHtmlBytes(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        String charset = "UTF-8";
        try {
            int probeLen = Math.min(bytes.length, 512);
            String head = new String(bytes, 0, probeLen, "ISO-8859-1");
            Matcher m = CHARSET_DECL_PATTERN.matcher(head);
            while (m.find()) {
                String cand = m.group(1).toLowerCase(Locale.US);
                if ("iso-8859-1".equals(cand) || "latin1".equals(cand) || "latin-1".equals(cand)) {
                    charset = "ISO-8859-1";
                    break;
                } else if ("windows-1252".equals(cand) || "cp1252".equals(cand)) {
                    charset = "windows-1252";
                    break;
                } else if ("utf-8".equals(cand) || "utf8".equals(cand)) {
                    charset = "UTF-8";
                    break;
                }
            }
        } catch (Exception ignored) {}

        try {
            String text = new String(stripBomBytes(bytes), charset);
            return text;
        } catch (Exception e) {
            try {
                return new String(stripBomBytes(bytes), "UTF-8");
            } catch (Exception ignored) {
                return "";
            }
        }
    }

    private static String normalizeEntryPath(String rawPath) {
        if (rawPath == null || rawPath.length() == 0) return "";
        String p = rawPath.replace('\\', '/');
        String[] parts = p.split("/");
        List<String> stack = new ArrayList<String>(parts.length);
        for (int i = 0; i < parts.length; i++) {
            String seg = parts[i];
            if (seg.length() == 0 || ".".equals(seg)) {
                continue;
            }
            if ("..".equals(seg)) {
                if (!stack.isEmpty()) {
                    stack.remove(stack.size() - 1);
                }
            } else {
                stack.add(seg);
            }
        }
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < stack.size(); i++) {
            if (i > 0) sb.append('/');
            sb.append(stack.get(i));
        }
        return sb.toString();
    }

    private static String decodePercentUtf8(String input) {
        if (input == null || input.indexOf('%') < 0) {
            return input == null ? "" : input;
        }
        byte[] out = new byte[input.length()];
        int pos = 0;
        int i = 0;
        int len = input.length();
        while (i < len) {
            char c = input.charAt(i);
            if (c == '%' && i + 2 < len) {
                int hi = hexDigit(input.charAt(i + 1));
                int lo = hexDigit(input.charAt(i + 2));
                if (hi >= 0 && lo >= 0) {
                    out[pos++] = (byte) ((hi << 4) | lo);
                    i += 3;
                    continue;
                }
            }
            if (c < 128) {
                out[pos++] = (byte) c;
            } else {
                try {
                    byte[] charBytes = String.valueOf(c).getBytes("UTF-8");
                    if (pos + charBytes.length > out.length) {
                        byte[] grown = new byte[out.length + charBytes.length + 16];
                        System.arraycopy(out, 0, grown, 0, pos);
                        out = grown;
                    }
                    System.arraycopy(charBytes, 0, out, pos, charBytes.length);
                    pos += charBytes.length;
                } catch (Exception ignored) {
                    out[pos++] = (byte) '?';
                }
            }
            i++;
        }
        try {
            return new String(out, 0, pos, "UTF-8");
        } catch (Exception e) {
            return input;
        }
    }

    private static int hexDigit(char c) {
        if (c >= '0' && c <= '9') return c - '0';
        if (c >= 'a' && c <= 'f') return 10 + (c - 'a');
        if (c >= 'A' && c <= 'F') return 10 + (c - 'A');
        return -1;
    }

    private static String cleanWhitespace(String text) {
        if (text == null) return "";
        return WS_PATTERN.matcher(text).replaceAll(" ").trim();
    }

    private static String unescapeBasicEntities(String text) {
        return text
                .replace("&amp;", "&")
                .replace("&lt;", "<")
                .replace("&gt;", ">")
                .replace("&quot;", "\"")
                .replace("&#39;", "'")
                .replace("&apos;", "'")
                .replace("&nbsp;", " ");
    }

    private static String stripExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot > 0 ? name.substring(0, dot) : name;
    }
}
