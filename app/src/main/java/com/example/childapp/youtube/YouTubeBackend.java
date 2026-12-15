public static StreamBundle loadStreamBundle(@NonNull String videoIdOrUrl) throws IOException, ExtractionException {
        ensureInitialized(appContextRef);
        String id = extractYouTubeVideoId(videoIdOrUrl);
        String url = !TextUtils.isEmpty(id) && !videoIdOrUrl.startsWith("http")
                ? "https://www.youtube.com/watch?v=" + id
                : videoIdOrUrl;

        StreamInfo info = null;
        ExtractionException lastEx = null;
        for (int attempt = 0; attempt < 2; attempt++) {
            try {
                info = StreamInfo.getInfo(ServiceList.YouTube, url);
                lastEx = null;
                break;
            } catch (ExtractionException e) {
                lastEx = e;
                String msg = e.getMessage() != null ? e.getMessage().toLowerCase(Locale.ROOT) : "";
                if (attempt == 0 && (msg.contains("reload") || msg.contains("bot") || msg.contains("sign") || msg.contains("unavailable"))) {
                    try {
                        Thread.sleep(350L);
                    } catch (InterruptedException ignored) {}
                } else {
                    throw e;
                }
            }
        }
        if (info == null) {
            throw lastEx != null ? lastEx : new ExtractionException("Failed to extract stream info");
        }

        String title = !TextUtils.isEmpty(info.getName()) ? info.getName() : "YouTube Video";
        String channel = !TextUtils.isEmpty(info.getUploaderName()) ? info.getUploaderName() : "YouTube";
        String avatar = pickAvatarUrl(info.getUploaderAvatars());
        String viewsText = info.getViewCount() > 0 ? (formatCount(info.getViewCount()) + " views") : "";
        String desc = extractDescription(info);
        long dur = Math.max(0L, info.getDuration());
        String thumb = pickBestThumbnailUrl(info.getThumbnails(), id);
        String uploadDate = "";
        try {
            if (info.getUploadDate() != null && info.getUploadDate().date() != null) {
                uploadDate = new SimpleDateFormat("dd MMM yyyy", Locale.US).format(info.getUploadDate().date().getTime());
            }
        } catch (Throwable ignored) {}

        String bestAudio = null;
        String bestAudioM4a = null;
        if (info.getAudioStreams() != null) {
            for (AudioStream as : info.getAudioStreams()) {
                if (as != null && !TextUtils.isEmpty(as.getContent())) {
                    if (bestAudio == null) bestAudio = as.getContent();
                    if (bestAudioM4a == null && as.getFormat() != null
                            && as.getFormat().getSuffix() != null
                            && as.getFormat().getSuffix().toLowerCase(Locale.ROOT).contains("m4a")) {
                        bestAudioM4a = as.getContent();
                    }
                }
            }
        }
        if (bestAudioM4a == null) bestAudioM4a = bestAudio;

        List<QualityOption> qualities = new ArrayList<>();
        String bestMuxed = null;
        String bestHdVideo = null;
        String bestHdLabel = "1080p";
        int maxHeight = 0;

        if (!TextUtils.isEmpty(info.getHlsUrl())) {
            qualities.add(new QualityOption("Live / HLS", 720, info.getHlsUrl(), null, true));
        }

        List<VideoStream> allVideoStreams = new ArrayList<>();
        if (info.getVideoStreams() != null) allVideoStreams.addAll(info.getVideoStreams());
        if (info.getVideoOnlyStreams() != null) allVideoStreams.addAll(info.getVideoOnlyStreams());

        Collections.sort(allVideoStreams, (a, b) -> Integer.compare(b.getHeight(), a.getHeight()));

        for (VideoStream vs : allVideoStreams) {
            if (vs == null || TextUtils.isEmpty(vs.getContent())) continue;
            int h = Math.max(0, vs.getHeight());
            String qLabel = h > 0 ? (h + "p" + (vs.isVideoOnly() ? "" : " (MP4)")) : "Stream";
            String pairAudio = vs.isVideoOnly() ? bestAudio : null;
            qualities.add(new QualityOption(qLabel, h, vs.getContent(), pairAudio, false));

            if (!vs.isVideoOnly() && bestMuxed == null) {
                bestMuxed = vs.getContent();
            }
            if (h >= maxHeight) {
                maxHeight = h;
                bestHdVideo = vs.getContent();
                if (h > 0) bestHdLabel = h + "p";
            }
        }

        if (qualities.isEmpty() && !TextUtils.isEmpty(bestAudio)) {
            qualities.add(new QualityOption("Audio Stream", 0, bestAudio, null, false));
        }

        List<SubtitleOption> subs = new ArrayList<>();
        if (info.getSubtitles() != null) {
            for (SubtitlesStream s : info.getSubtitles()) {
                if (s != null && !TextUtils.isEmpty(s.getContent())) {
                    String tag = !TextUtils.isEmpty(s.getLanguageTag()) ? s.getLanguageTag() : "CC";
                    subs.add(new SubtitleOption(tag, s.getContent()));
                }
            }
        }

        List<VideoItem> related = new ArrayList<>();
        if (info.getRelatedItems() != null) {
            for (InfoItem rel : info.getRelatedItems()) {
                if (rel instanceof StreamInfoItem) {
                    related.add(mapStreamItem((StreamInfoItem) rel));
                }
            }
        }

        VideoItem histItem = new VideoItem(id, url, title, channel, thumb, avatar, dur, info.getViewCount(), uploadDate, 0L);

        return new StreamBundle(
                title,
                channel,
                avatar,
                viewsText,
                desc,
                dur,
                qualities,
                bestAudio,
                subs,
                related,
                bestHdVideo,
                bestHdLabel,
                bestMuxed,
                bestAudioM4a,
                histItem
        );
    }