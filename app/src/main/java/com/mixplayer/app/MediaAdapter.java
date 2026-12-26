package com.mixplayer.app;

import android.graphics.Color;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.TextView;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public class MediaAdapter extends RecyclerView.Adapter<MediaAdapter.VH> {
    public interface OnItemClickListener { void onClick(MediaItemModel item, int pos); }
    public interface OnItemLongClickListener { void onLongClick(MediaItemModel item, int pos); }

    private final List<MediaItemModel> items;
    private final OnItemClickListener listener;
    private final OnItemLongClickListener longListener;
    public final Set<String> selectedUris = new HashSet<>();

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
        h.ivThumb.setImageResource(item.isFolder ? R.drawable.ic_folder :
                (item.isVideo ? R.drawable.ic_video : R.drawable.ic_music));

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

    @Override
    public int getItemCount() { return items.size(); }

    static class VH extends RecyclerView.ViewHolder {
        ImageView ivThumb;
        TextView tvTitle, tvMeta, tvNewBadge;
        VH(@NonNull View v) {
            super(v);
            ivThumb = v.findViewById(R.id.ivThumb);
            tvTitle = v.findViewById(R.id.tvTitle);
            tvMeta = v.findViewById(R.id.tvMeta);
            tvNewBadge = v.findViewById(R.id.tvNewBadge);
        }
    }
}
