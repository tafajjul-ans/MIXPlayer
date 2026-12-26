package com.mixplayer.app;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.util.LruCache;
import android.util.Size;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MediaAdapter extends RecyclerView.Adapter<MediaAdapter.VH> {
    public interface OnItemClickListener { void onClick(MediaItemModel item, int pos); }
    public interface OnItemLongClickListener { void onLongClick(MediaItemModel item, int pos); }

    private final List<MediaItemModel> items;
    private final OnItemClickListener listener;
    private final OnItemLongClickListener longListener;
    public final Set<String> selectedUris = new HashSet<>();

    private static final ExecutorService thumbExec = Executors.newFixedThreadPool(3);
    private static final Handler mainHandler = new Handler(Looper.getMainLooper());
    private static final LruCache<String, Bitmap> thumbCache = new LruCache<>(60);

    public MediaAdapter(List<MediaItemModel> items, OnItemClickListener listener, OnItemLongClickListener longListener) {
        this.items = items;
        this.listener = listener;
        this.longListener = longListener;
    }

    @NonNull
    @Override
    public VH onCreateViewHolder(@NonNull ViewGroup parent, int viewType) {
        View v = LayoutInflater.from(parent.getContext()).inflate(R.layout.item_media, parent, false);
        return new VH(v);
    }

    @Override
    public void onBindViewHolder(@NonNull VH h, int pos) {
        MediaItemModel item = items.get(pos);
        h.tvTitle.setText(item.title);
        h.tvMeta.setText(item.meta);
        h.tvNewBadge.setVisibility(item.isNew ? View.VISIBLE : View.GONE);

        // Duration badge & watch progress bar (for videos inside folder)
        if (!item.isFolder && item.isVideo) {
            if (item.durationText != null && !item.durationText.isEmpty()) {
                h.tvDurationBadge.setText(item.durationText);
                h.tvDurationBadge.setVisibility(View.VISIBLE);
            } else {
                h.tvDurationBadge.setVisibility(View.GONE);
            }
            if (item.watchPercent > 0) {
                h.pbWatchProgress.setProgress(Math.min(100, item.watchPercent));
                h.pbWatchProgress.setVisibility(View.VISIBLE);
            } else {
                h.pbWatchProgress.setVisibility(View.GONE);
            }
            loadVideoThumbnail(h.ivThumb, item.uri);
        } else {
            h.tvDurationBadge.setVisibility(View.GONE);
            h.pbWatchProgress.setVisibility(View.GONE);
            h.ivThumb.setTag(null);
            h.ivThumb.setScaleType(ImageView.ScaleType.CENTER_INSIDE);
            h.ivThumb.setImageResource(item.isFolder ? R.drawable.ic_folder : R.drawable.ic_music);
        }

        boolean selected = !item.isFolder && selectedUris.contains(item.uri);
        h.itemView.setBackgroundColor(selected ? Color.parseColor("#311B92") : Color.parseColor("#1A1A22"));

        h.itemView.setOnClickListener(v -> listener.onClick(item, h.getBindingAdapterPosition()));
        h.itemView.setOnLongClickListener(v -> {
            if (!item.isFolder && longListener != null) {
                longListener.onLongClick(item, h.getBindingAdapterPosition());
                return true;
            }
            return false;
        });
    }

    private void loadVideoThumbnail(ImageView iv, String uriStr) {
        iv.setTag(uriStr);
        iv.setScaleType(ImageView.ScaleType.CENTER_CROP);
        Bitmap cached = thumbCache.get(uriStr);
        if (cached != null) {
            iv.setImageBitmap(cached);
            return;
        }
        iv.setImageResource(R.drawable.ic_video);
        Context ctx = iv.getContext().getApplicationContext();
        thumbExec.execute(() -> {
            Bitmap bmp = null;
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    bmp = ctx.getContentResolver().loadThumbnail(Uri.parse(uriStr), new Size(320, 180), null);
                }
            } catch (Exception ignored) {}
            if (bmp != null) {
                thumbCache.put(uriStr, bmp);
                final Bitmap result = bmp;
                mainHandler.post(() -> {
                    if (uriStr.equals(iv.getTag())) {
                        iv.setImageBitmap(result);
                    }
                });
            }
        });
    }

    @Override
    public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        ImageView ivThumb;
        TextView tvTitle, tvMeta, tvNewBadge, tvDurationBadge;
        ProgressBar pbWatchProgress;
        VH(@NonNull View v) {
            super(v);
            ivThumb = v.findViewById(R.id.ivThumb);
            tvTitle = v.findViewById(R.id.tvTitle);
            tvMeta = v.findViewById(R.id.tvMeta);
            tvNewBadge = v.findViewById(R.id.tvNewBadge);
            tvDurationBadge = v.findViewById(R.id.tvDurationBadge);
            pbWatchProgress = v.findViewById(R.id.pbWatchProgress);
        }
    }
}
