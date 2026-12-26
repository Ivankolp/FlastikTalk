package org.nekit.ttproplus.utils;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import androidx.annotation.NonNull;
import org.schabi.newpipe.extractor.InfoItem;
import org.schabi.newpipe.extractor.ListExtractor;
import org.schabi.newpipe.extractor.NewPipe;
import org.schabi.newpipe.extractor.ServiceList;
import org.schabi.newpipe.extractor.downloader.Downloader;
import org.schabi.newpipe.extractor.downloader.Request;
import org.schabi.newpipe.extractor.downloader.Response;
import org.schabi.newpipe.extractor.exceptions.ReCaptchaException;
import org.schabi.newpipe.extractor.localization.Localization;
import org.schabi.newpipe.extractor.search.SearchExtractor;
import org.schabi.newpipe.extractor.stream.AudioStream;
import org.schabi.newpipe.extractor.stream.StreamInfo;
import org.schabi.newpipe.extractor.stream.StreamInfoItem;

public final class YouTubeExtractorHelper {
    private static final String USER_AGENT =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:128.0) Gecko/20100101 Firefox/128.0";
    private static volatile boolean initialized = false;

    public static final class SearchResult {
        public final String url;
        public final String title;
        public final String uploader;
        public final long durationSec;

        public SearchResult(String url, String title, String uploader, long durationSec) {
            this.url = url != null ? url : "";
            this.title = title != null ? title : "";
            this.uploader = uploader != null ? uploader : "";
            this.durationSec = durationSec;
        }
    }

    public static final class ResolvedAudio {
        public final String streamUrl;
        public final String title;
        public final String uploader;
        public final long durationSec;

        public ResolvedAudio(String streamUrl, String title, String uploader, long durationSec) {
            this.streamUrl = streamUrl;
            this.title = title != null ? title : "";
            this.uploader = uploader != null ? uploader : "";
            this.durationSec = durationSec;
        }
    }

    private YouTubeExtractorHelper() {}

    public static synchronized void ensureInitialized() {
        if (initialized) {
            return;
        }
        Localization loc = Localization.fromLocale(Locale.getDefault());
        NewPipe.init(new SimpleHttpDownloader(), loc);
        initialized = true;
    }

    public static List<SearchResult> search(String query) throws Exception {
        ensureInitialized();
        SearchExtractor extractor = ServiceList.YouTube.getSearchExtractor(
                query, Collections.emptyList(), "");
        extractor.fetchPage();
        ListExtractor.InfoItemsPage<InfoItem> page = extractor.getInitialPage();
        List<SearchResult> results = new ArrayList<>();
        if (page != null && page.getItems() != null) {
            for (InfoItem item : page.getItems()) {
                if (item instanceof StreamInfoItem) {
                    StreamInfoItem s = (StreamInfoItem) item;
                    results.add(new SearchResult(
                            s.getUrl(),
                            s.getName(),
                            s.getUploaderName(),
                            s.getDuration()
                    ));
                }
            }
        }
        return results;
    }

    public static ResolvedAudio resolveAudioStream(String videoUrl) throws Exception {
        ensureInitialized();
        StreamInfo info = StreamInfo.getInfo(ServiceList.YouTube, videoUrl);
        List<AudioStream> audioStreams = info.getAudioStreams();
        if (audioStreams == null || audioStreams.isEmpty()) {
            throw new IllegalStateException("No audio streams found for this YouTube video");
        }
        AudioStream best = null;
        for (AudioStream s : audioStreams) {
            if (s == null || s.getContent() == null || s.getContent().isEmpty()) {
                continue;
            }
            String mime = s.getFormat() != null && s.getFormat().mimeType != null
                    ? s.getFormat().mimeType.toLowerCase(Locale.ROOT) : "";
            if (mime.contains("mp4") || mime.contains("m4a")) {
                if (best == null || s.getAverageBitrate() > best.getAverageBitrate()) {
                    best = s;
                }
            }
        }
        if (best == null) {
            for (AudioStream s : audioStreams) {
                if (s == null || s.getContent() == null || s.getContent().isEmpty()) {
                    continue;
                }
                if (best == null || s.getAverageBitrate() > best.getAverageBitrate()) {
                    best = s;
                }
            }
        }
        if (best == null) {
            throw new IllegalStateException("No playable audio stream URL available");
        }
        return new ResolvedAudio(
                best.getContent(),
                info.getName(),
                info.getUploaderName(),
                info.getDuration()
        );
    }

    public static String formatDuration(long sec) {
        if (sec <= 0) {
            return "LIVE";
        }
        long h = sec / 3600;
        long m = (sec % 3600) / 60;
        long s = sec % 60;
        if (h > 0) {
            return String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s);
        }
        return String.format(Locale.getDefault(), "%d:%02d", m, s);
    }

    private static final class SimpleHttpDownloader extends Downloader {
        @Override
        public Response execute(@NonNull Request request) throws java.io.IOException, ReCaptchaException {
            HttpURLConnection conn = null;
            try {
                URL url = new URL(request.url());
                conn = (HttpURLConnection) url.openConnection();
                conn.setRequestMethod(request.httpMethod());
                conn.setConnectTimeout(15000);
                conn.setReadTimeout(20000);
                conn.setInstanceFollowRedirects(true);
                conn.setRequestProperty("User-Agent", USER_AGENT);
                conn.setRequestProperty("Accept-Language", "en-US,en;q=0.9");

                Map<String, List<String>> headers = request.headers();
                if (headers != null) {
                    for (Map.Entry<String, List<String>> entry : headers.entrySet()) {
                        String key = entry.getKey();
                        List<String> values = entry.getValue();
                        if (key != null && values != null && !values.isEmpty()) {
                            for (int i = 0; i < values.size(); i++) {
                                if (i == 0) {
                                    conn.setRequestProperty(key, values.get(i));
                                } else {
                                    conn.addRequestProperty(key, values.get(i));
                                }
                            }
                        }
                    }
                }

                byte[] dataToSend = request.dataToSend();
                if (dataToSend != null && dataToSend.length > 0) {
                    conn.setDoOutput(true);
                    try (OutputStream os = conn.getOutputStream()) {
                        os.write(dataToSend);
                    }
                }

                int code = conn.getResponseCode();
                if (code == 429) {
                    throw new ReCaptchaException("reCaptcha Challenge requested", request.url());
                }
                InputStream is = (code >= 200 && code < 400) ? conn.getInputStream() : conn.getErrorStream();
                String body = "";
                if (is != null) {
                    try (InputStream in = is; ByteArrayOutputStream bos = new ByteArrayOutputStream()) {
                        byte[] buf = new byte[8192];
                        int n;
                        while ((n = in.read(buf)) != -1) {
                            bos.write(buf, 0, n);
                        }
                        body = new String(bos.toByteArray(), StandardCharsets.UTF_8);
                    }
                }
                return new Response(
                        code,
                        conn.getResponseMessage(),
                        conn.getHeaderFields(),
                        body,
                        conn.getURL().toString()
                );
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
    }
}
