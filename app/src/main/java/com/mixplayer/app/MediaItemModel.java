package com.mixplayer.app;

public class MediaItemModel {
    public final String title;
    public final String uri;
    public final String meta;
    public final String folder;
    public final boolean isVideo;
    public final boolean isFolder;
    public final boolean isNew;
    public final int watchPercent;
    public final String durationText;

    public MediaItemModel(String title, String uri, String meta, String folder,
                          boolean isVideo, boolean isFolder, boolean isNew) {
        this(title, uri, meta, folder, isVideo, isFolder, isNew, 0, "");
    }

    public MediaItemModel(String title, String uri, String meta, String folder,
                          boolean isVideo, boolean isFolder, boolean isNew,
                          int watchPercent, String durationText) {
        this.title = title;
        this.uri = uri;
        this.meta = meta;
        this.folder = folder;
        this.isVideo = isVideo;
        this.isFolder = isFolder;
        this.isNew = isNew;
        this.watchPercent = watchPercent;
        this.durationText = durationText;
    }
}
